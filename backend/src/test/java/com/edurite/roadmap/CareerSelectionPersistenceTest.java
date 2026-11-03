package com.edurite.roadmap;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.edurite.roadmap.service.CareerSelectionService;
import com.edurite.career.entity.Career;
import com.edurite.career.repository.CareerRepository;
import com.edurite.student.entity.StudentProfile;
import com.edurite.student.repository.StudentProfileRepository;
import com.edurite.student.service.StudentContextService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.Principal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
class CareerSelectionPersistenceTest {
    @Test void selectionIsCanonicalPersistentAndStudentScoped() {
        var careers=mock(CareerRepository.class);var context=mock(StudentContextService.class);var profiles=mock(StudentProfileRepository.class);
        Principal owner=()->"owner",other=()->"other";
        var student=new StudentProfile();student.setPreferencesJson("{\"unrelated\":true,\"selectedProgramme\":\"old\"}");
        var second=new StudentProfile();second.setPreferencesJson("{}");
        when(context.requireStudent(owner)).thenReturn(student);when(context.requireStudent(other)).thenReturn(second);
        var career=new Career();career.setTitle("Engineer");when(careers.findFirstByTitleIgnoreCase("engineer")).thenReturn(Optional.of(career));
        var service=new CareerSelectionService(careers,context,profiles,new ObjectMapper());
        assertThat(service.selected(owner,"engineer").get("careerName")).isEqualTo("Engineer");
        verify(profiles).save(student);
        var restored=new CareerSelectionService(careers,context,profiles,new ObjectMapper());
        assertThat(restored.selected(owner,null).get("careerName")).isEqualTo("Engineer");
        assertThat(restored.selected(owner,null).get("programmeId")).isEmpty();
        assertThat(restored.selected(other,null).get("careerName")).isEmpty();
        assertThat(student.getPreferencesJson()).contains("unrelated");
        assertThatThrownBy(()->service.selected(owner,"Deleted career")).hasMessageContaining("catalogue");
        assertThat(service.selected(owner,null).get("careerName")).isEqualTo("Engineer");
    }
}
