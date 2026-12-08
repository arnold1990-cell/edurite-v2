package com.edurite.student;

import com.edurite.student.entity.StudentProfile;
import com.edurite.student.service.StudentProfileCompletionService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileCompletenessTest {

    @Test
    void uploadedDocumentsCannotSubstituteForCareerGoalsOrAcademicResults() {
        var profile = new StudentProfile();
        var service = new StudentProfileCompletionService();

        profile.setFirstName("Test");
        profile.setLastName("Student");
        profile.setPhone("0123456789");
        profile.setDateOfBirth(java.time.LocalDate.of(2005, 1, 1));
        profile.setQualificationLevel("High School");
        profile.setInterests("Technology");
        profile.setSkills("Problem solving");

        assertThat(service.calculateCompleteness(profile)).isEqualTo(75);
        assertThat(service.isProfileCompleted(profile)).isFalse();

        profile.setCvFileUrl("cv");
        assertThat(service.calculateCompleteness(profile)).isEqualTo(75);

        profile.setTranscriptFileUrl("transcript");
        assertThat(service.calculateCompleteness(profile)).isEqualTo(75);
        assertThat(service.isProfileCompleted(profile)).isFalse();

        profile.setCareerGoals("Become a software engineer");
        profile.setSubjectAchievementsJson(
                "[{\"subjectName\":\"Mathematics\",\"achievementLevel\":6}]"
        );

        assertThat(service.calculateCompleteness(profile)).isEqualTo(100);
        assertThat(service.isProfileCompleted(profile)).isTrue();
    }
}