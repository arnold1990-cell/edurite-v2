package com.edurite.ai.service;
import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;
class ProviderTokenUsageTest {
    @Test void capturesOnlyActualProviderMetadata() {
        try(var scope=ProviderTokenUsage.begin()) {
            ProviderTokenUsage.capture("gemini","{\"usageMetadata\":{\"promptTokenCount\":100,\"candidatesTokenCount\":40,\"totalTokenCount\":140}}");
            ProviderTokenUsage.capture("openai","{\"usage\":{\"prompt_tokens\":90,\"completion_tokens\":20,\"total_tokens\":110}}");
            ProviderTokenUsage.capture("gemini","{}");ProviderTokenUsage.capture("gemini",null);
            assertThat(scope.measurements()).containsExactly(new ProviderTokenUsage.Measurement("gemini",100,40,140L),new ProviderTokenUsage.Measurement("openai",90,20,110L));
        }
    }
    @Test void scopesDoNotLeakBetweenGenerations() {
        try(var first=ProviderTokenUsage.begin()) {ProviderTokenUsage.capture("openai","{\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":2}}");assertThat(first.measurements()).hasSize(1);}
        try(var next=ProviderTokenUsage.begin()) {assertThat(next.measurements()).isEmpty();}
    }
}
