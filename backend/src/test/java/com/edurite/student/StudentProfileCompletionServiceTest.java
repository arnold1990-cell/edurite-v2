package com.edurite.student;
import com.edurite.student.entity.StudentProfile;
import com.edurite.student.service.StudentProfileCompletionService;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class StudentProfileCompletionServiceTest {
 @Test void uploadedFileDoesNotCompleteMissingAcademicOrGoalSections() {
  var p=new StudentProfile(); var service=new StudentProfileCompletionService();
  p.setFirstName("Test");p.setLastName("Student");p.setPhone("0123456789");p.setDateOfBirth(java.time.LocalDate.of(2000,1,1));
  p.setQualificationLevel("NSC");p.setSkills("Coding");p.setInterests("Science");p.setTranscriptFileUrl("storage://doc");
  assertThat(service.calculateCompleteness(p)).isEqualTo(75); assertThat(service.isProfileCompleted(p)).isFalse();
  p.setCareerGoals("Explore engineering");p.setSubjectAchievementsJson("[{\"subjectName\":\"Mathematics\",\"achievementLevel\":6}]");
  assertThat(service.calculateCompleteness(p)).isEqualTo(100);
  p.setSkills("[]");assertThat(service.calculateCompleteness(p)).isEqualTo(85);
 }
}
