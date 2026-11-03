package com.edurite.student;
import com.edurite.ai.config.GeminiProperties;
import com.edurite.ai.service.GeminiService;
import com.edurite.student.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.nio.file.*;
class CertificateGeminiLiveTest {
 @Test @EnabledIfEnvironmentVariable(named="EDURITE_LIVE_GEMINI",matches="true")
 void syntheticScannedCertificateToRealGeminiGuidance() throws Exception {
  var settings=new Properties();
  for(var path:List.of(Path.of("../.env"),Path.of(".env"))) if(Files.exists(path)) try(var reader=Files.newBufferedReader(path)){settings.load(reader);}
  var config=new GeminiProperties();config.setApiKey(System.getenv().getOrDefault("GEMINI_API_KEY",settings.getProperty("GEMINI_API_KEY","")));
  config.setModel(System.getenv().getOrDefault("GEMINI_MODEL",settings.getProperty("GEMINI_MODEL","gemini-2.5-flash")));
  config.setBaseUrl(System.getenv().getOrDefault("GEMINI_BASE_URL",settings.getProperty("GEMINI_BASE_URL",config.getBaseUrl())));
  var gemini=new GeminiService(new ObjectMapper(),config,null);
  var catalogue=mock(StudentSubjectCatalogue.class);when(catalogue.canonicalize(anyString())).thenAnswer(i->i.getArgument(0));
  var extractor=new TranscriptExtractionService(catalogue);org.springframework.test.util.ReflectionTestUtils.setField(extractor,"gemini",gemini);
  var image=new java.awt.image.BufferedImage(1200,1000,java.awt.image.BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();
  g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,1200,1000);g.setColor(java.awt.Color.BLACK);g.setFont(new java.awt.Font("SansSerif",java.awt.Font.PLAIN,32));
  String[] lines={"SYNTHETIC TEST RECORD - NOT A VALID CERTIFICATE", "Umalusi National Senior Certificate", "Learner: Test Student", "Examination year: 2025", "Mathematics: 72%", "Physical Sciences: 68%", "English Home Language: 65%", "isiZulu First Additional Language: Level 5", "Outcome: Admission to bachelor's degree studies"};
  for(int i=0;i<lines.length;i++)g.drawString(lines[i],35,70+i*70);g.dispose();
  byte[] bytes;
  try(var pdf=new org.apache.pdfbox.pdmodel.PDDocument();var output=new java.io.ByteArrayOutputStream()) {
   var page=new org.apache.pdfbox.pdmodel.PDPage();pdf.addPage(page);
   try(var content=new org.apache.pdfbox.pdmodel.PDPageContentStream(pdf,page)){content.drawImage(org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(pdf,image),0,0,595,496);}
   pdf.save(output);bytes=output.toByteArray();
  }
  var result=extractor.extract(bytes,"synthetic.pdf");assertThat(result.subjects()).hasSize(4);
  assertThat(result.subjects()).anySatisfy(s->{assertThat(s.subjectName()).isEqualTo("Mathematics");assertThat(s.markPercentage()).isEqualTo(72);});
  assertThat(result.subjects()).anySatisfy(s->{assertThat(s.subjectName()).isEqualTo("isiZulu First Additional Language");assertThat(s.markPercentage()).isNull();assertThat(s.achievementLevel()).isEqualTo(5);});
  var evidence=result.subjects().stream().map(s->Map.of("subject",s.subjectName(),"result",s.markPercentage()==null?"Level "+s.achievementLevel():s.markPercentage()+"%")).toList();
  var advice=gemini.getCareerAdvice(new com.edurite.ai.dto.CareerAdviceRequest(result.qualification()+" "+new ObjectMapper().writeValueAsString(evidence),"Software development","not provided","not required"));
  assertThat(advice.recommendedCareers()).isNotEmpty();
 }
}
