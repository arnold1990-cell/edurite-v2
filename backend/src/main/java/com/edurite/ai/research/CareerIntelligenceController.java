package com.edurite.ai.research;

import com.edurite.subscription.service.*;
import com.edurite.security.service.CurrentUserService;
import com.fasterxml.jackson.databind.JsonNode;
import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/api/v1/student/career-intelligence", "/api/student/career-intelligence"})
public class CareerIntelligenceController {
    private final CareerIntelligenceService service;
    private final CurrentUserService users;
    private final EntitlementService entitlements;
    public CareerIntelligenceController(CareerIntelligenceService service, CurrentUserService users, EntitlementService entitlements) {
        this.service=service; this.users=users; this.entitlements=entitlements;
    }
    private void require(Principal p, CareerIntelligenceService.Kind kind) {
        entitlements.requireFeature(users.requireUser(p), feature(kind));
    }
    private Feature feature(CareerIntelligenceService.Kind kind) {
        return switch(kind) {
            case ROADMAP -> Feature.CAREER_ROADMAP_PERSONALISED;
            case READINESS -> Feature.ACADEMIC_ANALYSIS;
            case COMPARISON -> Feature.PERSONALISED_CAREER_RECOMMENDATIONS;
            case LEARNING -> Feature.CAREER_ROADMAP_ADVANCED;
            case INTERPRETATION -> Feature.CAREER_ROADMAP_PERSONALISED;
        };
    }
    @PostMapping public JsonNode generate(Principal p, @jakarta.validation.Valid @RequestBody CareerIntelligenceService.Request request) {
        if(request.kind()==null) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Generation kind required");
        require(p,request.kind()); return service.start(p,request);
    }
    @GetMapping public JsonNode status(Principal p, @RequestParam CareerIntelligenceService.Kind kind, @RequestParam(required=false) List<UUID> careerIds,
            @RequestParam(defaultValue="PROFILE") CareerIntelligenceService.Mode mode) {
        require(p,kind); return service.status(p,kind,careerIds,mode);
    }
    @GetMapping("/history") public JsonNode history(Principal p) {
        var user=users.requireUser(p); entitlements.requireFeature(user,Feature.CAREER_BASIC);
        var result=new com.fasterxml.jackson.databind.ObjectMapper().createArrayNode();
        for(var item:service.history(p)) {
            try { if(entitlements.hasFeature(user.getId(),feature(CareerIntelligenceService.Kind.valueOf(item.path("kind").asText())))) result.add(item); }
            catch(IllegalArgumentException ignored) { /* Unknown historical schemas are not exposed. */ }
        }
        return result;
    }
    @GetMapping("/favourites") public JsonNode favourites(Principal p) { entitlements.requireFeature(users.requireUser(p),Feature.SAVE_OPPORTUNITIES); return service.favourites(p,null,null); }
    @PutMapping("/{id}/progress") public JsonNode progress(Principal p,@PathVariable UUID id,@jakarta.validation.Valid @RequestBody CareerIntelligenceService.Progress input) {
        require(p,CareerIntelligenceService.Kind.LEARNING);return service.progress(p,id,input);
    }
    @PutMapping("/{id}/save") public JsonNode save(Principal p,@PathVariable UUID id) {entitlements.requireFeature(users.requireUser(p),Feature.CAREER_BASIC);return service.save(p,id);}
    @PostMapping("/{id}/save-career") public JsonNode saveCareer(Principal p,@PathVariable UUID id) {require(p,CareerIntelligenceService.Kind.ROADMAP);return service.saveCareer(p,id);}
    @PostMapping("/{id}/import-results") public JsonNode importResults(Principal p,@PathVariable UUID id,@jakarta.validation.Valid @RequestBody CareerIntelligenceService.ImportResults input) {
        require(p,CareerIntelligenceService.Kind.READINESS);return service.importResults(p,id,input);
    }
    public record Favourite(boolean favourite) {}
    @PutMapping("/favourites/{id}") public JsonNode favourite(Principal p,@PathVariable UUID id,@RequestBody Favourite request) {
        entitlements.requireFeature(users.requireUser(p),Feature.SAVE_OPPORTUNITIES); return service.favourites(p,id,request.favourite());
    }
}
