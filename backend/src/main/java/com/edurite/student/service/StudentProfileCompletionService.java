package com.edurite.student.service;

import com.edurite.student.entity.StudentProfile;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

@Service
public class StudentProfileCompletionService {

    private static final int PROFILE_COMPLETION_THRESHOLD = 100;

    public int calculateCompleteness(StudentProfile profile) {
        int score = 0;
        if (notBlank(profile.getFirstName())) score += 10;
        if (notBlank(profile.getLastName())) score += 10;
        if (notBlank(profile.getPhone())) score += 10;
        if (profile.getDateOfBirth() != null && profile.getDateOfBirth().isBefore(LocalDate.now())) score += 10;
        if (notBlank(profile.getQualificationLevel())) score += 10;
        if (hasList(profile.getSkills())) score += 15;
        if (hasList(profile.getInterests())) score += 10;
        if (notBlank(profile.getCareerGoals())) score += 10;
        if (hasAcademicResults(profile)) score += 15;
        return score;
    }

    public boolean isProfileCompleted(StudentProfile profile) {
        return calculateCompleteness(profile) >= PROFILE_COMPLETION_THRESHOLD;
    }

    private boolean hasList(String value) {
        return notBlank(value) && !value.trim().equals("[]") && !value.trim().equals("null") && !value.replaceAll("[\\s,\\[\\]\"]", "").isEmpty();
    }
    private boolean hasAcademicResults(StudentProfile profile) {
        try {
            var rows = new com.fasterxml.jackson.databind.ObjectMapper().readTree(profile.getSubjectAchievementsJson());
            if (!rows.isArray() || rows.isEmpty()) return false;
            for (var row : rows) {
                var mark = row.path("markPercentage"); var level = row.path("achievementLevel");
                if (row.path("subjectName").asText().isBlank() || !(mark.isIntegralNumber() && mark.asInt() >= 0 && mark.asInt() <= 100
                    || level.isIntegralNumber() && level.asInt() >= 1 && level.asInt() <= 7
                    || row.path("letterGrade").asText().matches("(?:[A-G][+*-]?|U)") && !row.path("curriculum").asText().isBlank())) return false;
            }
            return true;
        } catch (Exception ex) { return false; }
    }
    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}

