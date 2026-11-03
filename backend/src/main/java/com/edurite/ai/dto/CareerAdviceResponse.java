package com.edurite.ai.dto;

import java.util.List;

public record CareerAdviceResponse(
        List<RecommendedCareer> recommendedCareers,
        String planCode,
        Boolean premiumUnlocked,
        Integer careerSuggestionLimit,
        Boolean careerSuggestionsLimited,
        String upgradeMessage,
        String academicProfileVersion
) {

    public CareerAdviceResponse(List<RecommendedCareer> recommendedCareers, String planCode, Boolean premiumUnlocked, Integer careerSuggestionLimit, Boolean careerSuggestionsLimited, String upgradeMessage) {
        this(recommendedCareers, planCode, premiumUnlocked, careerSuggestionLimit, careerSuggestionsLimited, upgradeMessage, null);
    }
    public CareerAdviceResponse(List<RecommendedCareer> recommendedCareers) {
        this(recommendedCareers, null, null, null, null, null);
    }

    public record RecommendedCareer(
            String name,
            Integer matchScore,
            String reason,
            List<String> improvements
    ) {
    }
}

