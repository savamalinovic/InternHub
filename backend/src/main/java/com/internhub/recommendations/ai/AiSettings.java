package com.internhub.recommendations.ai;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("internhub.ai")
public record AiSettings(@DefaultValue("false") boolean enabled,
        @DefaultValue("groq") String provider, @DefaultValue("") String baseUrl,
        @DefaultValue("") String model, @DefaultValue("") String apiKey,
        @DefaultValue("30") int timeoutSeconds, @DefaultValue("5") int connectTimeoutSeconds,
        @DefaultValue("180") int totalTimeoutSeconds, @DefaultValue("2") int maxRetries,
        @DefaultValue("2") int retryMaxWaitSeconds, @DefaultValue("262144") int maxResponseBytes,
        @DefaultValue("20000") int maxPromptChars, @DefaultValue("8") int maxBatchInternships,
        @DefaultValue("2048") int maxOutputTokens, @DefaultValue("8192") int ollamaContextSize) {
    public AiSettings {
        provider = value(provider, "groq").toLowerCase(Locale.ROOT);
        if (!Set.of("groq", "gemini", "ollama").contains(provider)) throw invalid();
        baseUrl = value(baseUrl, switch (provider) {
            case "groq" -> "https://api.groq.com/openai/v1";
            case "gemini" -> "https://generativelanguage.googleapis.com/v1beta/openai";
            default -> "http://localhost:11434";
        }).replaceAll("/+$", "");
        model = value(model, switch (provider) {
            case "groq" -> "openai/gpt-oss-20b";
            case "gemini" -> "gemini-3.5-flash-lite";
            default -> "qwen3:1.7b";
        });
        apiKey = apiKey == null ? "" : apiKey.strip();
        // Keep malformed secret values out of configuration-binding diagnostics.
        if (apiKey.length() > 4096 || apiKey.codePoints().anyMatch(c -> c < 33 || c > 126)) apiKey = "";
        if (model.length() > 100 || model.codePoints().anyMatch(Character::isWhitespace)
                || model.codePoints().anyMatch(Character::isISOControl)) throw invalid();
        if (timeoutSeconds < 1 || timeoutSeconds > 300 || connectTimeoutSeconds < 1 || connectTimeoutSeconds > 60
                || totalTimeoutSeconds < 1 || totalTimeoutSeconds > 600 || maxRetries < 0 || maxRetries > 2
                || retryMaxWaitSeconds < 0 || retryMaxWaitSeconds > 2 || maxResponseBytes < 256 || maxResponseBytes > 1048576
                || maxPromptChars < 2000 || maxPromptChars > 200000 || maxBatchInternships < 1 || maxBatchInternships > 100
                || maxOutputTokens < 128 || maxOutputTokens > 16384 || ollamaContextSize < 1024 || ollamaContextSize > 131072) throw invalid();
        try {
            URI uri = URI.create(baseUrl);
            String host = uri.getHost();
            boolean loopback = host != null && Set.of("localhost", "127.0.0.1", "::1", "[::1]").contains(host.toLowerCase(Locale.ROOT));
            if (!uri.isAbsolute() || host == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || uri.getPort() == 0 || uri.getPort() > 65535
                    || !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme()) && loopback))) throw invalid();
        } catch (IllegalArgumentException exception) { throw invalid(); }
    }
    private static String value(String supplied, String fallback) { return supplied == null || supplied.isBlank() ? fallback : supplied.strip(); }
    private static IllegalArgumentException invalid() { return new IllegalArgumentException("Invalid AI service configuration"); }
    public boolean configured() { return enabled && (!apiKey.isEmpty() || provider.equals("ollama")); }
    @Override public String toString() { return "AiSettings[configuration=redacted]"; }
}
