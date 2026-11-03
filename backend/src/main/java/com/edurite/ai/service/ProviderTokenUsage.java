package com.edurite.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.slf4j.LoggerFactory;

/** Exact provider-reported counts only. No token estimates or prompt content are logged. */
public final class ProviderTokenUsage {
    public record Measurement(String provider, long inputTokens, long outputTokens, Long totalTokens) {}
    private static final ThreadLocal<Scope> CURRENT=new ThreadLocal<>();
    private static final ObjectMapper MAPPER=new ObjectMapper();
    private ProviderTokenUsage() {}
    public static Scope begin() { var scope=new Scope(CURRENT.get()); CURRENT.set(scope); return scope; }
    public static void capture(String provider,String response) {
        try {
            var root=MAPPER.readTree(response);
            var usage=root.path(provider.equals("gemini")?"usageMetadata":"usage");
            var input=usage.path(provider.equals("gemini")?"promptTokenCount":"prompt_tokens");
            var output=usage.path(provider.equals("gemini")?"candidatesTokenCount":"completion_tokens");
            var total=usage.path(provider.equals("gemini")?"totalTokenCount":"total_tokens");
            if(!input.canConvertToLong() || !output.canConvertToLong() || input.asLong()<0 || output.asLong()<0) return;
            var measurement=new Measurement(provider,input.asLong(),output.asLong(),total.canConvertToLong() && total.asLong()>=0 ? total.asLong() : null);
            var scope=CURRENT.get();if(scope!=null) scope.values.add(measurement);
            LoggerFactory.getLogger(ProviderTokenUsage.class).info("AI token usage: provider={}, inputTokens={}, outputTokens={}, totalTokens={}",provider,measurement.inputTokens(),measurement.outputTokens(),measurement.totalTokens());
        } catch(Exception ignored) { /* Missing provider usage is unavailable, never estimated. */ }
    }
    public static final class Scope implements AutoCloseable {
        private final Scope previous;
        private final List<Measurement> values=new ArrayList<>();
        private Scope(Scope previous) {this.previous=previous;}
        public List<Measurement> measurements() {return List.copyOf(values);}
        @Override public void close() {if(previous==null) CURRENT.remove();else CURRENT.set(previous);}
    }
}
