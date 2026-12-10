package com.edurite.ai.research;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.edurite.ai.service.AiProviderOrchestratorService;
import com.edurite.career.entity.Career;
import com.edurite.career.repository.CareerRepository;
import com.edurite.student.dto.StudentProfileDto;
import com.edurite.student.entity.StudentProfile;
import com.edurite.student.repository.*;
import com.edurite.student.service.*;
import com.edurite.subscription.service.AiUsageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.Principal;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class CareerIntelligenceServiceTest {
    final StudentContextService students=mock(StudentContextService.class);
    final StudentService api=mock(StudentService.class);
    final StudentProfileRepository profiles=mock(StudentProfileRepository.class);
    final SavedCareerRepository saved=mock(SavedCareerRepository.class);
    final CareerRepository careers=mock(CareerRepository.class);
    final ProfileGuidanceContext context=mock(ProfileGuidanceContext.class);
    final ResearchCatalogueService catalogue=mock(ResearchCatalogueService.class);
    final com.edurite.ai.service.GeminiService ai=mock(com.edurite.ai.service.GeminiService.class);
    final AiUsageService usage=mock(AiUsageService.class);
    final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();
    final Principal principal=()->"student@example.test";
    final UUID owner=UUID.randomUUID(),reservation=UUID.randomUUID(),careerId=UUID.randomUUID();
    final StudentProfile student=new StudentProfile();
    CareerIntelligenceService service;
    String valid="""
        {"title":"Career roadmap","summary":"Based on the saved grade.","sections":[
          {"title":"School","description":"Continue current subjects.","activities":["Review results"],"duration":"Varies"},
          {"title":"Training","description":"Review supported qualifications.","activities":["Consult official programme evidence"],"duration":"Varies"}],
          "skills":["Problem solving"],"challenges":["Confirm requirements"]}
        """;
    @BeforeEach void setup() {
        try {
            var node=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree(valid);
            var stages=node.putArray("sections");
            for(var title:List.of("Starting point", "School subjects and priorities", "Education and alternative pathways", "Skills projects and experience", "Career entry", "Milestones", "Immediate next actions")) {
                var stage=stages.addObject();stage.put("title",title);stage.put("description","Advice based on recorded evidence");stage.put("duration","Indicative; varies");stage.putArray("activities").add("Review next action");
            }
            valid=node.toString();
        } catch(Exception ex) {throw new IllegalStateException(ex);}
        student.setId(UUID.randomUUID());student.setUserId(owner);student.setPreferencesJson("{\"selectedCareer\":\"Engineer\",\"unrelatedSetting\":true}");
        when(students.requireStudent(principal)).thenReturn(student);
        when(profiles.findByUserIdForUpdate(owner)).thenReturn(Optional.of(student));
        try { when(api.getProfile(principal)).thenReturn(mapper.readValue("{\"selectedGrade\":\"Grade 11\",\"subjectAchievements\":[{\"subjectName\":\"Mathematics\",\"markPercentage\":70}]}",StudentProfileDto.class)); }
        catch(Exception ex) { throw new IllegalStateException(ex); }
        when(context.describe(student)).thenReturn("{\"grade\":\"Grade 11\",\"interests\":[\"Engineering\"]}");
        var career=new Career();career.setId(careerId);career.setTitle("Engineer");when(careers.findFirstByTitleIgnoreCase("Engineer")).thenReturn(Optional.of(career));when(careers.findById(careerId)).thenReturn(Optional.of(career));
        when(catalogue.match(any(),any())).thenReturn(List.of());when(usage.reserve(owner)).thenReturn(reservation);when(ai.generateContent(any())).thenReturn(valid);
        var tx=mock(PlatformTransactionManager.class);when(tx.getTransaction(any())).thenAnswer(i->new SimpleTransactionStatus());
        service=new CareerIntelligenceService(students,api,profiles,saved,careers,context,catalogue,mock(AiProviderOrchestratorService.class),usage,mapper,tx,ai,new ManualCareerContext(catalogue,mapper));
    }
    @AfterEach void close() {if(service!=null) service.close();}
    CareerIntelligenceService.Request request() {return new CareerIntelligenceService.Request(CareerIntelligenceService.Kind.ROADMAP,UUID.randomUUID(),List.of(),false);}
    @Test void readDoesNotCallProviderOrReserveUsage() {
        assertThat(service.status(principal,CareerIntelligenceService.Kind.ROADMAP,List.of()).path("status").asText()).isEqualTo("IDLE");
        verifyNoInteractions(ai,usage);
    }
    @Test void schemaRejectsMissingFieldsWrongTypesTrailingDataAndUnverifiedClaims() throws Exception {
        assertThat(service.validate(valid).path("sections")).hasSize(7);
        for(String bad:List.of("{}",valid+" {}",valid.replace("Problem solving","94% match"),valid.replace("Confirm requirements","https://invented.example"),valid.replace("\"skills\":[\"Problem solving\"]","\"skills\":12")))
            assertThatThrownBy(()->service.validate(bad)).isInstanceOf(Exception.class);
    }
    @Test void rejectsUnsavedComparisonAndMissingResultsBeforeReservingCredits() {
        assertThatThrownBy(()->service.start(principal,new CareerIntelligenceService.Request(CareerIntelligenceService.Kind.COMPARISON,UUID.randomUUID(),List.of(careerId,UUID.randomUUID()),false))).hasMessageContaining("saved careers");
        when(api.getProfile(principal)).thenReturn(new StudentProfileDto(null,null,null,null,null,null,null,null,null,null,"Grade 11",List.of(),List.of(),List.of(),List.of(),List.of(),null,null,null,false,0,null));
        assertThatThrownBy(()->service.start(principal,new CareerIntelligenceService.Request(CareerIntelligenceService.Kind.READINESS,UUID.randomUUID(),List.of(),false))).hasMessageContaining("academic results");
        verifyNoInteractions(ai,usage);
    }
    @Test void persistsSuccessfulGenerationCachesItAndInvalidatesAfterProfileChanges() throws Exception {
        service.start(principal,request());verify(usage,timeout(3000)).finish(reservation,true);
        var loaded=service.status(principal,CareerIntelligenceService.Kind.ROADMAP,List.of());assertThat(loaded.path("status").asText()).isEqualTo("SUCCEEDED");assertThat(loaded.has("reservation")).isFalse();
        service.start(principal,request());verify(usage,times(1)).reserve(owner);verify(ai,times(1)).generateContent(any());
        assertThat(service.history(principal)).hasSize(1);assertThat(mapper.readTree(student.getPreferencesJson()).path("unrelatedSetting").asBoolean()).isTrue();
        when(context.describe(student)).thenReturn("{\"grade\":\"Grade 12\"}");
        assertThat(service.status(principal,CareerIntelligenceService.Kind.ROADMAP,List.of()).path("status").asText()).isEqualTo("STALE");
    }
    @Test void concurrentRetryUsesOneProviderRequestAndReservation() throws Exception {
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        when(ai.generateContent(any())).thenAnswer(i->{entered.countDown();release.await(3,TimeUnit.SECONDS);return valid;});
        service.start(principal,request());assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();service.start(principal,request());
        verify(usage,times(1)).reserve(owner);verify(ai,times(1)).generateContent(any());release.countDown();verify(usage,timeout(3000)).finish(reservation,true);
    }
    @Test void invalidProviderOutputReleasesReservationAndDoesNotEnterHistory() throws Exception {
        when(ai.generateContent(any())).thenReturn("{}");
        service.start(principal, request());

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        String status;

        do {
            status = service.status(
                    principal,
                    CareerIntelligenceService.Kind.ROADMAP,
                    List.of()
            ).path("status").asText();

            if ("FAILED".equals(status)) {
                break;
            }

            Thread.sleep(10);
        } while (System.nanoTime() < deadline);

        assertThat(status).isEqualTo("FAILED");
        verify(usage, timeout(3000)).finish(reservation, false);
        assertThat(service.history(principal)).isEmpty();
    }
    @Test void repairsMalformedProviderOutputOnceWithinTheSameReservation() {
        when(ai.generateContent(any())).thenReturn(valid.replace("Confirm requirements","94% match"),valid);
        service.start(principal,request());
        verify(usage,timeout(3000)).finish(reservation,true);
        verify(usage,times(1)).reserve(owner);verify(ai,times(2)).generateContent(any());
        verify(ai).generateContent(argThat(prompt -> prompt.contains("OUTPUT CORRECTION")));
        assertThat(service.history(principal)).hasSize(1);
    }
    @Test void favouriteRequiresSavedCareerAndPreservesOtherPreferences() throws Exception {
        assertThatThrownBy(()->service.favourites(principal,careerId,true)).hasMessageContaining("Save this career first");
        when(saved.existsByStudentIdAndCareerId(student.getId(),careerId)).thenReturn(true);
        assertThat(service.favourites(principal,careerId,true).path(careerId.toString()).asBoolean()).isTrue();
        assertThat(service.favourites(principal,careerId,false).has(careerId.toString())).isFalse();verifyNoInteractions(ai,usage);
    }
    @Test void incompleteRoadmapIsRejected() throws Exception {
        var incomplete=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree(valid);
        ((com.fasterxml.jackson.databind.node.ArrayNode)incomplete.path("sections")).remove(6);
        assertThatThrownBy(()->service.validateForKind(CareerIntelligenceService.Kind.ROADMAP,incomplete.toString())).hasMessageContaining("Incomplete");
    }
    @Test void failedRegenerationRetainsHistoryAndCanRetry() {
        service.start(principal,request()); verify(usage,timeout(3000)).finish(reservation,true);
        when(ai.generateContent(any())).thenThrow(new RuntimeException("Unavailable"));
        service.start(principal,new CareerIntelligenceService.Request(CareerIntelligenceService.Kind.ROADMAP,UUID.randomUUID(),List.of(),true));
        verify(usage,timeout(3000)).finish(reservation,false);
        assertThat(service.history(principal)).hasSize(1);
        doReturn(valid).when(ai).generateContent(any());
        service.start(principal,request());verify(usage,timeout(3000).times(2)).finish(reservation,true);
        assertThat(service.history(principal)).hasSize(2);
    }
    @Test void missingCareerAndGradeFailBeforeCallingProvider() throws Exception {
        student.setPreferencesJson("{}");
        assertThatThrownBy(()->service.start(principal,request())).hasMessageContaining("Change Career");
        student.setPreferencesJson("{\"selectedCareer\":\"Engineer\"}");
        when(api.getProfile(principal)).thenReturn(mapper.readValue("{\"subjectAchievements\":[]}",StudentProfileDto.class));
        assertThatThrownBy(()->service.start(principal,request())).hasMessageContaining("grade");
        verifyNoInteractions(ai,usage);
    }
    @Test
    @Tag("live-gemini")
    void liveGeminiRoadmapPassesProductionValidation() throws Exception {
        var settings=new java.util.Properties();
        for(var path:List.of(java.nio.file.Path.of("../.env"),java.nio.file.Path.of(".env"))) if(java.nio.file.Files.exists(path)) try(var reader=java.nio.file.Files.newBufferedReader(path)){settings.load(reader);}
        var config=new com.edurite.ai.config.GeminiProperties();
        config.setApiKey(System.getenv().getOrDefault("GEMINI_API_KEY",settings.getProperty("GEMINI_API_KEY","")));
        config.setModel(System.getenv().getOrDefault("GEMINI_MODEL",settings.getProperty("GEMINI_MODEL","gemini-2.5-flash")));
        assertThat(config.getApiKey().isBlank()).as("Local Gemini credential present").isFalse();
        var provider=new com.edurite.ai.service.GeminiService(mapper,config,null);
        when(ai.generateContent(any())).thenAnswer(call->provider.generateContent(call.getArgument(0)));
        service.start(principal,request());
        long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(120);
        while(System.nanoTime()<deadline) {
            String status=service.status(principal,CareerIntelligenceService.Kind.ROADMAP,List.of()).path("status").asText();
            if(status.equals("SUCCEEDED") || status.equals("FAILED")) break;
            Thread.sleep(200);
        }
        assertThat(service.status(principal,CareerIntelligenceService.Kind.ROADMAP,List.of()).path("status").asText()).isEqualTo("SUCCEEDED");
        verify(usage).finish(reservation,true);
        assertThat(service.history(principal).get(0).path("result").path("sections")).hasSize(7);
    }
    @Test void studentCannotReadAnotherStudentsRoadmaps() {
        service.start(principal,request());verify(usage,timeout(3000)).finish(reservation,true);
        Principal other=()->"other@example.test";
        var otherStudent=new StudentProfile();otherStudent.setId(UUID.randomUUID());otherStudent.setUserId(UUID.randomUUID());otherStudent.setPreferencesJson("{}");
        when(students.requireStudent(other)).thenReturn(otherStudent);
        when(profiles.findByUserIdForUpdate(otherStudent.getUserId())).thenReturn(Optional.of(otherStudent));
        assertThat(service.history(other)).isEmpty();
        assertThat(service.status(other,CareerIntelligenceService.Kind.ROADMAP,List.of()).path("status").asText()).isEqualTo("IDLE");
        assertThat(service.history(principal)).hasSize(1);
    }
    @Test void manualRoadmapUsesOnlySuppliedEducation() {
        var input=new ManualCareerContext.Input("Engineer","Botswana","Grade 11",null,null,null,null,null,null);
        service.start(principal,new CareerIntelligenceService.Request(CareerIntelligenceService.Kind.ROADMAP,UUID.randomUUID(),List.of(),false,CareerIntelligenceService.Mode.MANUAL,input));
        verify(usage,timeout(3000)).finish(reservation,true);
        verifyNoInteractions(api,context);
        verify(ai).generateContent(argThat(prompt->prompt.contains("Botswana") && prompt.contains("Grade 11") && !prompt.contains("assessmentStrengths")));
        assertThat(service.status(principal,CareerIntelligenceService.Kind.ROADMAP,List.of(),CareerIntelligenceService.Mode.MANUAL).path("status").asText()).isEqualTo("SUCCEEDED");
    }
    @Test void manualRoadmapRejectsStaleSharedGoal() {
        var input=new ManualCareerContext.Input("Doctor","Botswana","Grade 11",null,null,null,null,null,null);
        assertThatThrownBy(()->service.start(principal,new CareerIntelligenceService.Request(CareerIntelligenceService.Kind.ROADMAP,UUID.randomUUID(),List.of(),false,CareerIntelligenceService.Mode.MANUAL,input))).hasMessageContaining("Change Career");
        verifyNoInteractions(ai,usage);
    }
    @Test void quotaFailureNeverDispatchesProvider() {
        when(usage.reserve(owner)).thenThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(()->service.start(principal,request())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);verifyNoInteractions(ai);
    }
}
