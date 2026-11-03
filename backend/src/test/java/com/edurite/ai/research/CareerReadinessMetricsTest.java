package com.edurite.ai.research;
import static org.assertj.core.api.Assertions.*;
import static com.edurite.ai.research.CareerResearchDtos.*;
import java.util.*;
import org.junit.jupiter.api.Test;
class CareerReadinessMetricsTest {
    ProgrammeFinding programme(List<SubjectCheck> subjects,List<String> unknown) {
        return new ProgrammeFinding("p","Institution","South Africa","Programme","Degree",null,null,null,null,null,null,null,null,"Verified",new Eligibility(ProgrammeEligibilityService.GAP,null,null,null,subjects,List.of(),unknown),List.of());
    }
    @Test void deterministicCoverageAndPercentagePointGaps() {
        var m=CareerReadinessMetrics.calculate(programme(List.of(new SubjectCheck("Maths","65%","70%","Gap",true),new SubjectCheck("English","75%","60%","Met",true)),List.of()));
        assertThat(m.score()).isEqualTo(50);assertThat(m.percentagePointGaps()).containsExactly("5 percentage points","0 percentage points");
    }
    @Test void incompleteIncompatibleOrUnreviewedEvidenceHasNoScore() {
        assertThat(CareerReadinessMetrics.calculate(programme(List.of(),List.of())).score()).isNull();
        assertThat(CareerReadinessMetrics.calculate(programme(List.of(new SubjectCheck("Maths","65%","70%","Gap",false)),List.of())).score()).isNull();
        assertThat(CareerReadinessMetrics.calculate(programme(List.of(new SubjectCheck("Maths","65%","70%","Gap",true)),List.of("Curriculum incompatible"))).score()).isNull();
    }
    @Test void neverConvertsLevelsIntoPercentagePoints() {
        assertThat(CareerReadinessMetrics.percentageGap(new SubjectCheck("Maths","Level 4","Level 5","Gap",true))).isEqualTo("Not a percentage threshold");
        assertThat(CareerReadinessMetrics.percentageGap(new SubjectCheck("Maths","65%","70%","Unknown",false))).isEqualTo("Not comparable");
    }
}
