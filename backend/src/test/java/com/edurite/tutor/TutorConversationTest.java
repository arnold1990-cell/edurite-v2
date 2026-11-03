package com.edurite.tutor;

import com.edurite.tutor.service.TutorService;
import com.edurite.tutor.repository.*;
import com.edurite.tutor.entity.*;
import com.edurite.tutor.dto.TutorDtos.*;
import com.edurite.student.entity.StudentProfile;
import com.edurite.student.service.StudentContextService;
import com.edurite.ai.service.*;
import com.edurite.subscription.service.AiUsageService;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TutorConversationTest {
    final StudentContextService context = mock(StudentContextService.class);
    final TutorSessionRepository sessions = mock(TutorSessionRepository.class);
    final TutorMessageRepository messages = mock(TutorMessageRepository.class);
    final AiProviderOrchestratorService ai = mock(AiProviderOrchestratorService.class);
    final GeminiService gemini = mock(GeminiService.class);
    final AiUsageService usage = mock(AiUsageService.class);
    final TutorService service = new TutorService(context, sessions, messages, ai);
    final java.security.Principal alice = () -> "alice", bob = () -> "bob";
    final StudentProfile owner = new StudentProfile(), other = new StudentProfile();
    final Map<UUID, TutorSession> chats = new HashMap<>();
    final List<TutorMessage> rows = new ArrayList<>();
    @BeforeEach void setup() {
        owner.setId(UUID.randomUUID()); owner.setUserId(UUID.randomUUID()); owner.setSelectedGrade("Grade 10");
        other.setId(UUID.randomUUID()); other.setUserId(UUID.randomUUID());
        when(context.requireStudent(alice)).thenReturn(owner); when(context.requireStudent(bob)).thenReturn(other);
        ReflectionTestUtils.setField(service, "usage", usage); ReflectionTestUtils.setField(service, "gemini", gemini);
        when(usage.reserve(any())).thenReturn(UUID.randomUUID());
        when(sessions.save(any())).thenAnswer(call -> { TutorSession s = call.getArgument(0); if (s.getId() == null) s.setId(UUID.randomUUID()); chats.put(s.getId(), s); return s; });
        when(sessions.findByIdAndStudentId(any(), any())).thenAnswer(call -> Optional.ofNullable(chats.get(call.getArgument(0))).filter(s -> s.getStudentId().equals(call.getArgument(1))));
        when(sessions.findByStudentIdOrderByUpdatedAtDesc(any())).thenAnswer(call -> chats.values().stream().filter(s -> s.getStudentId().equals(call.getArgument(0))).toList());
        when(messages.save(any())).thenAnswer(call -> { TutorMessage m = call.getArgument(0); if (m.getId() == null) { m.setId(UUID.randomUUID()); rows.add(m); } return m; });
        when(messages.findBySessionIdOrderByCreatedAtAsc(any())).thenAnswer(call -> rows.stream().filter(m -> m.getSessionId().equals(call.getArgument(0))).toList());
        when(messages.findBySessionIdAndClientMessageId(any(), any())).thenAnswer(call -> rows.stream().filter(m -> m.getSessionId().equals(call.getArgument(0)) && Objects.equals(m.getClientMessageId(), call.getArgument(1))).findFirst());
        when(ai.generateContent(any())).thenReturn("Factor into (x-2)(x-3). The roots are 2 and 3.");
    }
    UUID create(String subject) { return service.createSession(alice, new TutorSessionRequest(subject, null)).id(); }
    TutorAskRequest turn(UUID id, String subject, String question, String key) { return new TutorAskRequest(id, subject, question, key); }
    @Test void followupsReloadAndSeparateChats() {
        UUID math = create("MATHEMATICS");
        service.ask(alice, turn(math,"MATHEMATICS","Solve quadratic x²-5x+6=0","one"));
        assertThat(service.getSession(alice, math).messages()).hasSize(2);
        service.ask(alice, turn(math,"MATHEMATICS","Explain that again","two"));
        verify(ai).generateContent(argThat(p -> p.contains("Explain that again") && p.contains("(x-2)(x-3)") && p.contains("Grade 10")));
        UUID english = create("ENGLISH");
        service.ask(alice, turn(english,"ENGLISH","Explain English verbs","three"));
        verify(ai).generateContent(argThat(p -> p.contains("Explain English verbs") && !p.contains("quadratic") && !p.contains("(x-2)")));
        service.ask(alice, turn(math,"MATHEMATICS","Check my answer: 2 and 3","four"));
        assertThat(service.getSession(alice, math).messages()).hasSize(6);
        assertThat(service.getSession(alice, english).messages()).hasSize(2);
        assertThat(service.listSessions(bob)).isEmpty();
    }
    @Test void everyReadAndWriteRejectsAnotherOwner() {
        UUID id = create("MATHEMATICS");
        assertThatThrownBy(() -> service.getSession(bob,id)).hasMessageContaining("not found");
        assertThatThrownBy(() -> service.updateSession(bob,id,new TutorSessionUpdateRequest("Stolen",null))).hasMessageContaining("not found");
        assertThatThrownBy(() -> service.deleteSession(bob,id)).hasMessageContaining("not found");
        assertThatThrownBy(() -> service.ask(bob,turn(id,"MATHEMATICS","Hello","x"))).hasMessageContaining("not found");
        verifyNoInteractions(usage,ai);
    }
    @Test void replayReturnsTheOriginalAnswerWithoutUsageEvenAfterLaterTurns() {
        UUID id = create("MATHEMATICS"); var request = turn(id,"MATHEMATICS","First","same");
        when(ai.generateContent(any())).thenReturn("first reply", "second reply");
        service.ask(alice,request); service.ask(alice,turn(id,"MATHEMATICS","Second","next"));
        assertThat(service.ask(alice,request).answer()).isEqualTo("first reply");
        assertThat(rows).hasSize(4); verify(usage,times(2)).reserve(any()); verify(ai,times(2)).generateContent(any());
        assertThatThrownBy(() -> service.ask(alice,turn(id,"MATHEMATICS","Different","same"))).hasMessageContaining("another message");
        assertThatThrownBy(() -> service.ask(alice,turn(id,"MATHEMATICS","first reply","reply:same"))).hasMessageContaining("Reserved request ID");
    }
    @Test void failureSavesStatusAndRetryReusesTheQuestionAndChargesOnlySuccess() {
        UUID id = create("MATHEMATICS"); var request = turn(id,"MATHEMATICS","Help","retry");
        when(ai.generateContent(any())).thenThrow(new IllegalStateException("offline")).thenReturn("Recovered");
        assertThatThrownBy(() -> service.ask(alice,request)).isInstanceOf(TutorService.TutorGenerationFailure.class);
        assertThat(rows).hasSize(1); assertThat(rows.get(0).getGenerationStatus()).isEqualTo("FAILED");
        service.ask(alice,request); service.ask(alice,request);
        assertThat(rows).hasSize(2); assertThat(rows.get(0).getGenerationStatus()).isEqualTo("COMPLETED");
        verify(usage).finish(any(),eq(false)); verify(usage).finish(any(),eq(true));
    }
    @Test void longConversationUsesDurableSummaryWithoutDeletingHistory() {
        UUID id = create("MATHEMATICS");
        when(ai.generateContent(startsWith("Summarize"))).thenReturn("Learner is solving quadratic equations and confuses signs.");
        for (int i=0;i<26;i++) service.ask(alice,turn(id,"MATHEMATICS","Question " + i,"key"+i));
        assertThat(chats.get(id).getConversationSummary()).contains("confuses signs");
        assertThat(service.getSession(alice,id).messages()).hasSize(52);
        verify(ai,atLeastOnce()).generateContent(argThat(p -> p.contains("Conversation summary: Learner is solving quadratic equations")));
    }
    @Test void requestedResearchUsesSearchAndNeverFallsBackToUnresearchedOutput() {
        UUID id = create("SCIENCE");
        when(gemini.generateResearchedTutorContent(any())).thenThrow(new IllegalStateException("No sources"));
        assertThatThrownBy(() -> service.ask(alice,turn(id,"SCIENCE","Find current sources about climate","research"))).isInstanceOf(TutorService.TutorGenerationFailure.class);
        verify(gemini).generateResearchedTutorContent(any()); verifyNoInteractions(ai);
        assertThat(rows).hasSize(1);
    }
    @Test void contextBudgetAlsoSummarizesVeryLongIndividualReplies() {
        UUID id = create("MATHEMATICS");
        when(ai.generateContent(any())).thenReturn("Long worked example. ".repeat(4000));
        service.ask(alice,turn(id,"MATHEMATICS","Explain quadratics","long"));
        doReturn("Earlier worked example covered quadratic roots.").when(ai).generateContent(startsWith("Summarize"));
        doReturn("The roots satisfy the equation.").when(ai).generateContent(startsWith("You are"));
        service.ask(alice,turn(id,"MATHEMATICS","Why?","followup"));
        assertThat(chats.get(id).getSummaryMessageCount()).isEqualTo(2);
        verify(ai).generateContent(argThat(p -> p.startsWith("You are") && p.contains("Earlier worked example") && p.length() < 20000));
        assertThat(rows.get(1).getMessage()).isEqualTo("Long worked example. ".repeat(4000).trim());
    }
}
