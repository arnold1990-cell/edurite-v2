package com.edurite.ai.research;

import static com.edurite.ai.research.CareerResearchDtos.*;
import java.util.*;
import java.util.regex.Pattern;

/** Requirement coverage, never an admission probability. Each published condition has equal weight. */
public final class CareerReadinessMetrics {
    private CareerReadinessMetrics() {}
    public record Metric(String programmeId, Integer score, String methodology, List<String> percentagePointGaps) {}
    public static Metric calculate(ProgrammeFinding programme) {
        var e=programme.eligibility();
        var gaps=e.subjects().stream().map(CareerReadinessMetrics::percentageGap).toList();
        boolean supported=e.uncheckedConditions().isEmpty() && !e.subjects().isEmpty()
            && e.subjects().stream().allMatch(s -> s.reviewed() && Set.of("Met","Gap").contains(s.status()))
            && Set.of(ProgrammeEligibilityService.MEETS,ProgrammeEligibilityService.GAP).contains(e.status());
        int count=e.subjects().size();
        long met=e.subjects().stream().filter(s -> s.status().equals("Met")).count();
        if(e.requiredAps()!=null) {
            if(e.studentAps()==null) supported=false;
            else { count++; if(e.studentAps()>=e.requiredAps()) met++; }
        }
        return new Metric(programme.id(),supported ? (int)Math.round(100.0*met/count) : null,
            "Equal-weight percentage of individually published academic conditions met, including APS only when the programme explicitly supports it. Requires reviewed, comparable results and no unchecked conditions. This is not an admission probability or guarantee.",gaps);
    }
    static String percentageGap(SubjectCheck subject) {
        if(!Set.of("Met","Gap").contains(subject.status())) return "Not comparable";
        var actual=Pattern.compile("^(\\d{1,3})%$").matcher(subject.studentResult());
        var needed=Pattern.compile("(?i)^(?:minimum\\s+|at least\\s+)?(\\d{1,3})\\s*%\\+?$").matcher(subject.requirement().trim());
        if(!actual.matches() || !needed.matches()) return "Not a percentage threshold";
        int a=Integer.parseInt(actual.group(1)),n=Integer.parseInt(needed.group(1));
        if(a>100 || n>100) return "Not comparable";
        return Math.max(0,n-a)+" percentage points";
    }
}
