package com.edurite.ai.research;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.edurite.security.service.CurrentUserService;
import com.edurite.subscription.service.*;
import com.edurite.user.entity.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.Principal;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
class CareerIntelligenceControllerTest {
    final CareerIntelligenceService service=mock(CareerIntelligenceService.class);
    final CurrentUserService users=mock(CurrentUserService.class);
    final EntitlementService entitlements=mock(EntitlementService.class);
    final Principal owner=()->"owner@example.test";
    final User user=new User();
    MockMvc mvc;
    @BeforeEach void setup(){when(users.requireUser(owner)).thenReturn(user);mvc=MockMvcBuilders.standaloneSetup(new CareerIntelligenceController(service,users,entitlements)).build();}
    @Test void validatesRequestBeforeDispatch() throws Exception {
        for(String body:new String[]{"{}","{\"kind\":\"ROADMAP\"}","{\"kind\":\"UNKNOWN\"}"})
            mvc.perform(post("/api/student/career-intelligence").principal(owner).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void enforcesBackendFeatureBeforeCallingAi() throws Exception {
        doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN)).when(entitlements).requireFeature(user,Feature.ACADEMIC_ANALYSIS);
        mvc.perform(post("/api/student/career-intelligence").principal(owner).contentType(MediaType.APPLICATION_JSON).content("{\"kind\":\"READINESS\",\"requestKey\":\""+UUID.randomUUID()+"\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void statusPassesAuthenticatedPrincipalAndRequiresCorrectFeature() throws Exception {
        when(service.status(owner,CareerIntelligenceService.Kind.ROADMAP,null,CareerIntelligenceService.Mode.PROFILE)).thenReturn(new ObjectMapper().createObjectNode().put("status","IDLE"));
        mvc.perform(get("/api/v1/student/career-intelligence").principal(owner).param("kind","ROADMAP")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IDLE"));
        verify(entitlements).requireFeature(user,Feature.CAREER_ROADMAP_PERSONALISED);
        verify(service).status(owner,CareerIntelligenceService.Kind.ROADMAP,null,CareerIntelligenceService.Mode.PROFILE);
    }
    @Test void manualStatusKeepsIndependentGenerationMode() throws Exception {
        when(service.status(owner,CareerIntelligenceService.Kind.ROADMAP,null,CareerIntelligenceService.Mode.MANUAL)).thenReturn(new ObjectMapper().createObjectNode().put("status","IDLE"));
        mvc.perform(get("/api/student/career-intelligence").principal(owner).param("kind","ROADMAP").param("mode","MANUAL")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IDLE"));
        verify(service).status(owner,CareerIntelligenceService.Kind.ROADMAP,null,CareerIntelligenceService.Mode.MANUAL);
    }
}
