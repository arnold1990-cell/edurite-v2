package com.edurite.ai.research;
import static org.assertj.core.api.Assertions.*;
import com.edurite.ai.config.GeminiProperties;
import com.edurite.ai.service.GeminiService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
class ResearchNarrativeLiveTest {
    @Test
    @EnabledIfEnvironmentVariable(named="EDURITE_LIVE_GEMINI",matches="true")
    void realGeminiGuidancePassesTheResearchValidator() throws Exception {
        var settings=new Properties();
        for(var path:List.of(Path.of("../.env"),Path.of(".env"))) if(Files.exists(path)) try(var reader=Files.newBufferedReader(path)){settings.load(reader);}
        var config=new GeminiProperties();
        config.setApiKey(System.getenv().getOrDefault("GEMINI_API_KEY",settings.getProperty("GEMINI_API_KEY","")));
        config.setModel(System.getenv().getOrDefault("GEMINI_MODEL",settings.getProperty("GEMINI_MODEL","gemini-2.5-flash")));
        assertThat(config.getApiKey().isBlank()).as("Local Gemini credential present").isFalse();
        var mapper=new ObjectMapper();
        var narrative=new ResearchNarrativeService(new GeminiService(mapper,config,null),mapper);
        var academic=new CareerResearchDtos.AcademicAnalysis("Grade 11",null,List.of(),List.of(),List.of(),List.of(),List.of("Software development"),List.of(),"Explore technology careers",List.of("No academic marks or verified admission requirements supplied."));
        var career=new CareerResearchDtos.CareerFinding("synthetic-career","Software Developer","Technology","Build software",0,"Exploratory","Recorded technology interest",List.of(),List.of(),List.of(),List.of(),List.of());
        var result=narrative.generate(academic,List.of(career),List.of(),academic.limitations());
        assertThat(result.assessment()).isNotBlank();assertThat(result.researchSummary()).isNotBlank();assertThat(result.nextSteps()).isNotEmpty();assertThat(result.sourceUrls()).isEmpty();
    }
}
