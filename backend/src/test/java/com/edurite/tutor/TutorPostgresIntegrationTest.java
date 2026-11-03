package com.edurite.tutor;

import com.edurite.tutor.service.TutorService;
import com.edurite.tutor.entity.*;
import com.edurite.tutor.repository.*;
import com.edurite.tutor.dto.TutorDtos.*;
import com.edurite.ai.service.*;
import com.edurite.student.service.StudentContextService;
import com.edurite.student.entity.StudentProfile;
import com.edurite.subscription.service.*;
import com.edurite.subscription.entity.PlanType;
import java.util.*;
import java.nio.file.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real migrations, repositories, locks and transactions; isolated schema, mocked provider only. */
@EnabledIfEnvironmentVariable(named="EDURITE_TRIAL_TEST_DB_URL",matches="jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost):.*")
class TutorPostgresIntegrationTest {
    @Test void persistedTurnsRetriesConcurrencyAndOwnership() throws Exception {
        String schema = "tutor_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("EDURITE_TRIAL_TEST_DB_URL");
        var admin = new DriverManagerDataSource(url, System.getenv("EDURITE_TRIAL_TEST_DB_USER"), System.getenv("EDURITE_TRIAL_TEST_DB_PASSWORD"));
        var adminJdbc = new JdbcTemplate(admin); adminJdbc.execute("CREATE SCHEMA " + schema);
        LocalContainerEntityManagerFactoryBean factory = null;
        try {
            var ds = new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema,
                System.getenv("EDURITE_TRIAL_TEST_DB_USER"), System.getenv("EDURITE_TRIAL_TEST_DB_PASSWORD"));
            var jdbc = new JdbcTemplate(ds);
            jdbc.execute("CREATE TABLE students(id UUID PRIMARY KEY)"); jdbc.execute("CREATE TABLE users(id UUID PRIMARY KEY)");
            String legacy = Files.readString(Path.of("src/main/resources/db/migration/V33__student_feature_modules.sql"));
            jdbc.execute(legacy.substring(legacy.indexOf("CREATE TABLE IF NOT EXISTS tutor_sessions"), legacy.indexOf("CREATE TABLE IF NOT EXISTS university_applications")));
            UUID ownerId=UUID.randomUUID(), userId=UUID.randomUUID(), legacyId=UUID.randomUUID();
            jdbc.update("insert into students(id) values (?)", ownerId); jdbc.update("insert into users(id) values (?)", userId);
            jdbc.update("insert into tutor_sessions(id,student_id,subject,title) values (?,?,'MATHEMATICS','Legacy session')",legacyId,ownerId);
            jdbc.update("insert into tutor_messages(session_id,sender,message) values (?,'STUDENT','Old question')",legacyId);
            jdbc.execute(Files.readString(Path.of("src/main/resources/db/migration/V85__tutor_persistent_conversations.sql")));
            jdbc.execute(Files.readString(Path.of("src/main/resources/db/migration/V86__tutor_request_uniqueness.sql")));
            jdbc.execute("CREATE TABLE student_ai_usage(id UUID PRIMARY KEY,user_id UUID,period_start DATE,status VARCHAR(16),created_at TIMESTAMPTZ)");
            factory = new LocalContainerEntityManagerFactoryBean(); factory.setDataSource(ds);
            factory.setPackagesToScan("com.edurite.tutor.entity"); factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto","validate")); factory.afterPropertiesSet();
            var emf = factory.getObject(); var tx = new JpaTransactionManager(emf); tx.setDataSource(ds);
            var em = SharedEntityManagerCreator.createSharedEntityManager(emf);
            var repositories = new JpaRepositoryFactory(em);
            var context = mock(StudentContextService.class); var ai=mock(AiProviderOrchestratorService.class);
            var entitlement=mock(EntitlementService.class); when(entitlement.plan(any())).thenReturn(PlanType.PRO);
            var usage = new AiUsageService(jdbc,entitlement);
            var target=new TutorService(context,repositories.getRepository(TutorSessionRepository.class),repositories.getRepository(TutorMessageRepository.class),ai);
            ReflectionTestUtils.setField(target,"usage",usage); ReflectionTestUtils.setField(target,"gemini",mock(GeminiService.class));
            var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
            proxy.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));
            var service = (TutorService)proxy.getProxy();
            java.security.Principal alice=()->"alice", bob=()->"bob";
            var owner=new StudentProfile(); owner.setId(ownerId); owner.setUserId(userId);
            var other=new StudentProfile(); other.setId(UUID.randomUUID()); other.setUserId(UUID.randomUUID());
            when(context.requireStudent(alice)).thenReturn(owner); when(context.requireStudent(bob)).thenReturn(other);
            when(ai.generateContent(any())).thenReturn("Roots are 2 and 3.");
            assertThat(service.getSession(alice,legacyId).messages()).singleElement().satisfies(m -> assertThat(m.message()).isEqualTo("Old question"));
            UUID chat=service.createSession(alice,new TutorSessionRequest("MATHEMATICS",null)).id();
            var request=new TutorAskRequest(chat,"MATHEMATICS","Quadratic equations","request-1");
            try(var executor=Executors.newFixedThreadPool(2)) {
                var a=executor.submit(()->service.ask(alice,request)); var b=executor.submit(()->service.ask(alice,request));
                assertThat(a.get(30,TimeUnit.SECONDS).answer()).isEqualTo(b.get(30,TimeUnit.SECONDS).answer());
            }
            assertThat(service.getSession(alice,chat).messages()).hasSize(2);
            assertThat(usage.current(userId).used()).isEqualTo(1); verify(ai,times(1)).generateContent(any());
            service.ask(alice,new TutorAskRequest(chat,"MATHEMATICS","Explain that again","request-2"));
            verify(ai).generateContent(argThat(p -> p.contains("Roots are 2 and 3.") && p.contains("Explain that again")));
            when(ai.generateContent(any())).thenThrow(new IllegalStateException("offline"));
            var retry=new TutorAskRequest(chat,"MATHEMATICS","Check my answer","retry");
            assertThatThrownBy(()->service.ask(alice,retry)).isInstanceOf(TutorService.TutorGenerationFailure.class);
            assertThat(service.getSession(alice,chat).messages().get(4).status()).isEqualTo("FAILED");
            assertThat(usage.current(userId).used()).isEqualTo(2);
            doReturn("Correct.").when(ai).generateContent(any()); service.ask(alice,retry);
            assertThat(service.getSession(alice,chat).messages()).hasSize(6); assertThat(usage.current(userId).used()).isEqualTo(3);
            assertThatThrownBy(()->service.getSession(bob,chat)).hasMessageContaining("not found");
            assertThatThrownBy(()->service.ask(bob,request)).hasMessageContaining("not found");
            service.deleteSession(alice,chat);
            assertThat(jdbc.queryForObject("select count(*) from tutor_messages where session_id=?",Integer.class,chat)).isZero();
        } finally {
            if (factory != null) factory.destroy();
            adminJdbc.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }
}
