package com.edurite.ai.research;

import com.edurite.recommendation.dto.RecommendationItemDto;
import com.edurite.student.dto.StudentSubjectAchievementDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Deliberately has no student/profile dependency: manual evidence cannot inherit saved profile data. */
@Service
public class ManualCareerContext {
    public record Subject(@NotBlank @Size(max=100) String subject, @NotNull @Min(0) @Max(100) Integer mark) {}
    public record Input(@NotBlank @Size(max=500) String topic, @Size(max=100) String country,
            @Size(max=100) String educationLevel, @Size(max=30) String knowledgeLevel,
            @Size(max=1000) String learningGoal, @Min(1) @Max(104) Integer studyWeeks,
            @Size(max=100) String curriculum, @Size(max=200) String institution,
            @Size(max=30) List<@NotNull @Valid Subject> subjects) {}
    private final ResearchCatalogueService catalogue;
    private final ObjectMapper mapper;
    public ManualCareerContext(ResearchCatalogueService catalogue,ObjectMapper mapper) {this.catalogue=catalogue;this.mapper=mapper;}

    public ObjectNode build(CareerIntelligenceService.Kind kind,Input input) {
        if(input==null || input.topic()==null || input.topic().isBlank() || input.topic().length()>500) throw invalid("Enter a career, qualification, subject or skill.");
        var violations=jakarta.validation.Validation.buildDefaultValidatorFactory();
        try { if(!violations.getValidator().validate(input).isEmpty()) throw invalid("Review your manual inputs. Subjects need unique names and whole-number marks from 0 to 100."); }
        finally {violations.close();}
        if(kind==CareerIntelligenceService.Kind.COMPARISON) throw invalid("Career comparison uses saved careers.");
        if(kind==CareerIntelligenceService.Kind.ROADMAP || kind==CareerIntelligenceService.Kind.READINESS) {
            if(blank(input.country()) || blank(input.educationLevel())) throw invalid("Select a country and current education level.");
        }
        if(kind==CareerIntelligenceService.Kind.LEARNING && (blank(input.learningGoal()) || !Set.of("Beginner","Intermediate","Advanced").contains(Objects.toString(input.knowledgeLevel(),"")) || input.studyWeeks()==null))
            throw invalid("Select your knowledge level, learning goal and study duration.");
        var subjects=input.subjects()==null ? List.<Subject>of() : input.subjects();
        if(subjects.stream().map(s -> s.subject().strip().toLowerCase(Locale.ROOT)).distinct().count()!=subjects.size()) throw invalid("Remove duplicate subjects before generating.");
        if(kind==CareerIntelligenceService.Kind.READINESS && (subjects.isEmpty() || blank(input.curriculum()))) throw invalid("Enter your curriculum and at least one subject and mark.");
        var results=results(input);
        // Programme and institution facts come exclusively from the existing controlled catalogue.
        var programmes=kind==CareerIntelligenceService.Kind.INTERPRETATION || kind==CareerIntelligenceService.Kind.LEARNING ? List.<CareerResearchDtos.ProgrammeFinding>of()
            : catalogue.match(List.of(new RecommendationItemDto("manual",input.topic().strip(),0,"Manual exploration")),results).stream()
                .filter(p -> input.country().equalsIgnoreCase(Objects.toString(p.country(),"")))
                .filter(p -> blank(input.institution()) || input.institution().equalsIgnoreCase(p.institution())).toList();
        var data=mapper.createObjectNode();
        data.put("mode","MANUAL");data.set("manual",mapper.valueToTree(input));
        data.set("subjects",mapper.valueToTree(results));data.set("programmes",mapper.valueToTree(programmes));
        data.set("readinessMetrics",mapper.valueToTree(programmes.stream().map(CareerReadinessMetrics::calculate).toList()));
        data.putArray("careers").addObject().put("id","manual").put("title",input.topic().strip());
        data.put("requirementsNotice",programmes.isEmpty()?"Admission requirements could not be verified.":"Check each programme's verification status. Manually entered marks are self-reported; eligibility is provisional.");
        return data;
    }
    public static List<StudentSubjectAchievementDto> results(Input input) {
        boolean nsc="South Africa".equalsIgnoreCase(input.country()) && Set.of("NSC","CAPS","IEB").contains(Objects.toString(input.curriculum(),"").toUpperCase(Locale.ROOT));
        return (input.subjects()==null?List.<Subject>of():input.subjects()).stream().map(s -> new StudentSubjectAchievementDto(s.subject().strip(),
            nsc?com.edurite.roadmap.service.CareerRoadmapService.nscAchievementLevel(s.mark()):null,s.mark(),"MANUAL_EXPLORATION",false,null,null,input.curriculum(),"PERCENTAGE",null,null)).toList();
    }
    private static boolean blank(String s) {return s==null || s.isBlank();}
    private static ResponseStatusException invalid(String s) {return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,s);}
}
