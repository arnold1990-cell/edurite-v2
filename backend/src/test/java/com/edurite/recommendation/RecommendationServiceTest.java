package com.edurite.recommendation;

import com.edurite.recommendation.service.RecommendationService;
import com.edurite.psychometric.service.PsychometricService;
import com.edurite.student.entity.StudentProfile;
import com.edurite.student.dto.StudentProfileDto;
import com.edurite.student.service.StudentService;
import com.edurite.student.service.ProfileGuidanceContext;
import com.edurite.subscription.service.StudentPlanAccessService;
import com.edurite.career.entity.Career;
import com.edurite.career.repository.CareerRepository;
import com.edurite.course.repository.CourseRepository;
import com.edurite.ai.service.GeminiService;
import com.edurite.ai.dto.CareerAdviceResponse;
import com.edurite.student.repository.StudentPreferenceRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;

class RecommendationServiceTest {

 @Test void interestsChangeTopMatchesAndUseRealIds() {
  var students=mock(StudentService.class);
  var access=mock(StudentPlanAccessService.class);
  var psycho=mock(PsychometricService.class);
  var careers=mock(CareerRepository.class);
  var courses=mock(CourseRepository.class);
  var preferences=mock(StudentPreferenceRepository.class);
  var gemini=mock(GeminiService.class);
  var context=mock(ProfileGuidanceContext.class);
  var mapper=new ObjectMapper();

  var entity=new StudentProfile();
  entity.setId(UUID.randomUUID());
  entity.setUserId(UUID.randomUUID());
  entity.setPreferencesJson("{}");
  java.security.Principal principal=()->"student@example.com";

  when(students.getProfileEntity(principal)).thenReturn(entity);
  when(access.resolveByUserId(entity.getUserId())).thenReturn(
      new StudentPlanAccessService.StudentPlanAccess("PLAN_PREMIUM","ACTIVE",true,null,null));

  Career nurse=career("Nurse","health helping communication");
  Career developer=career("Software Developer","technology software analytical");
  when(careers.findAll()).thenReturn(List.of(nurse,developer));
  when(context.describe(entity)).thenReturn("Mathematics 70%");

  var service=new RecommendationService(
      students,access,psycho,careers,courses,preferences,mapper,gemini,context);

  when(gemini.getCareerAdvice(any())).thenAnswer(i -> {
    var request=(com.edurite.ai.dto.CareerAdviceRequest)i.getArgument(0);
    assertThat(request.qualificationLevel()).contains("Mathematics 70%");
    return new CareerAdviceResponse(List.of(
        new CareerAdviceResponse.RecommendedCareer(
            request.interests().contains("technology")?"Software Developer":"Nurse",
            null,"Mathematics 70% supports quantitative learning",
            List.of("Eligibility unverified"))));
  });

  when(students.getProfile(principal)).thenReturn(profile(List.of("technology")));
  var first=service.generateForStudent(principal);
  assertThat(first.suggestedCareers().getFirst().id()).isEqualTo(developer.getId().toString());

  when(students.getProfile(principal)).thenReturn(profile(List.of("health")));
  var second=service.generateForStudent(principal);
  assertThat(second.suggestedCareers().getFirst().id()).isEqualTo(nurse.getId().toString());
  assertThat(second.suggestedCareers()).hasSize(1);
  assertThat(second.suggestedCoursesOrImprovements()).isEmpty();
  assertThat(second.suggestedBursaries()).isEmpty();

  doThrow(new IllegalStateException("Gemini unavailable"))
      .when(gemini).getCareerAdvice(any());
  org.assertj.core.api.Assertions.assertThatThrownBy(
      () -> service.generateForStudent(principal))
      .hasMessage("Gemini unavailable");
 }

 @Test void premiumReturnsEverySupportedCareerBeyondTwelveButBasicLimitRemainsExplicit() {
  var students=mock(StudentService.class);
  var access=mock(StudentPlanAccessService.class);
  var psycho=mock(PsychometricService.class);
  var careers=mock(CareerRepository.class);
  var courses=mock(CourseRepository.class);
  var preferences=mock(StudentPreferenceRepository.class);
  var gemini=mock(GeminiService.class);
  var context=mock(ProfileGuidanceContext.class);
  var mapper=new ObjectMapper();

  var entity=new StudentProfile();
  entity.setId(UUID.randomUUID());
  entity.setUserId(UUID.randomUUID());
  entity.setPreferencesJson("{}");
  java.security.Principal principal=()->"student@example.com";

  when(students.getProfileEntity(principal)).thenReturn(entity);
  when(students.getProfile(principal)).thenReturn(profile(List.of("technology")));
  when(careers.findAll()).thenReturn(
      java.util.stream.IntStream.range(0,18)
          .mapToObj(i->career("Technology career "+i,"technology analytical work"))
          .toList());
  when(context.describe(entity)).thenReturn("Mathematics 70%");
  when(gemini.getCareerAdvice(any())).thenReturn(
      new CareerAdviceResponse(java.util.stream.IntStream.range(0,18)
          .mapToObj(i->new CareerAdviceResponse.RecommendedCareer(
              "Technology career "+i,null,"Mathematics 70%",List.of()))
          .toList()));

  var service=new RecommendationService(
      students,access,psycho,careers,courses,preferences,mapper,gemini,context);

  when(access.resolveByUserId(entity.getUserId())).thenReturn(
      new StudentPlanAccessService.StudentPlanAccess("PLAN_PREMIUM","ACTIVE",true,null,null));
  assertThat(service.generateForStudent(principal).suggestedCareers()).hasSize(18);

  when(access.resolveByUserId(entity.getUserId())).thenReturn(
      new StudentPlanAccessService.StudentPlanAccess(
          "PLAN_BASIC","ACTIVE",false,3,"Upgrade for more catalogue matches"));
  var basic=service.generateForStudent(principal);
  assertThat(basic.suggestedCareers()).hasSize(3);
  assertThat(basic.careerSuggestionsLimited()).isTrue();
 }

 @Test void letterGradeOnlyProfileCanGenerateWithoutTranscriptOrInventedPercentage() {
  var students=mock(StudentService.class);
  var access=mock(StudentPlanAccessService.class);
  var psycho=mock(PsychometricService.class);
  var careers=mock(CareerRepository.class);
  var courses=mock(CourseRepository.class);
  var preferences=mock(StudentPreferenceRepository.class);
  var gemini=mock(GeminiService.class);
  var context=mock(ProfileGuidanceContext.class);
  var mapper=new ObjectMapper();

  var entity=new StudentProfile();
  entity.setId(UUID.randomUUID());
  entity.setUserId(UUID.randomUUID());
  entity.setPreferencesJson("{}");
  java.security.Principal actor=()->"isolated@example.test";

  var profile=new StudentProfileDto(
      UUID.randomUUID(),"Test","Student","isolated@example.test",
      null,null,null,null,null,null,"Grade 12",
      List.of(new com.edurite.student.dto.StudentSubjectAchievementDto(
          "Physics",null,null,"MANUAL",false,null,null,
          "IGCSE","Letter",null,null,"A*")),
      List.of(),List.of(),List.of(),List.of(),
      null,null,null,false,20,null);

  when(students.getProfile(actor)).thenReturn(profile);
  when(students.getProfileEntity(actor)).thenReturn(entity);
  when(access.resolveByUserId(entity.getUserId())).thenReturn(
      new StudentPlanAccessService.StudentPlanAccess("PLAN_BASIC","ACTIVE",false,3,null));
  when(careers.findAll()).thenReturn(List.of(career("Engineer","Physics")));
  when(context.describe(entity)).thenReturn(
      "Physics: IGCSE grade A*, percentage absent");
  when(gemini.getCareerAdvice(any())).thenReturn(
      new CareerAdviceResponse(List.of(
          new CareerAdviceResponse.RecommendedCareer(
              "Engineer",null,
              "Explore physics-related careers; eligibility unverified",
              List.of()))));

  var service=new RecommendationService(
      students,access,psycho,careers,courses,preferences,mapper,gemini,context);

  var result=service.generateForStudent(actor);
  assertThat(result.inputsUsed())
      .contains("Saved academic results: Physics grade A*");
  assertThat(result.suggestedCareers()).hasSize(1);
 }

 private Career career(String name,String description) {
  var c=new Career();
  c.setId(UUID.randomUUID());
  c.setTitle(name);
  c.setDescription(description);
  return c;
 }

 private StudentProfileDto profile(List<String> interests) {
  return new StudentProfileDto(
      UUID.randomUUID(),"Test","Student","student@example.com",
      null,null,null,null,null,null,"Grade 12",
      List.of(new com.edurite.student.dto.StudentSubjectAchievementDto(
          "Mathematics",6,70,"MANUAL",false,null,null)),
      List.of(),List.of(),List.of(),interests,
      null,null,null,false,20,null);
 }
}
