package com.airtribe.recruiter.infrastructure.parser;

import jakarta.inject.Singleton;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Singleton
public class MetaDataExtractor {

    private static final Pattern YEARS_EXPERIENCE_PATTERN = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*\\+?\\s*(?:years?|yrs?)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Map<String, String> SKILL_ALIASES = Map.ofEntries(
            Map.entry("react.js", "react"),
            Map.entry("reactjs", "react"),
            Map.entry("node.js", "nodejs"),
            Map.entry("node", "nodejs"),
            Map.entry("vue.js", "vue"),
            Map.entry("vuejs", "vue"),
            Map.entry("next.js", "nextjs"),
            Map.entry("express.js", "expressjs"),
            Map.entry("spring-boot", "spring boot"),
            Map.entry("springboot", "spring boot"),
            Map.entry("postgresql", "postgres"),
            Map.entry("k8s", "kubernetes")
    );

    public String computeSha256(String text) {
        if (text == null) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String canonical = text.replace("\r\n", "\n").trim();
            byte[] hashBytes = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available in JVM", e);
        }
    }

    public String normalizeSkill(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }

        String cleaned = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");

        if (cleaned.equals("c++") || cleaned.equals("c#") || cleaned.equals("f#")) {
            return cleaned;
        }

        if (SKILL_ALIASES.containsKey(cleaned)) {
            return SKILL_ALIASES.get(cleaned);
        }

        cleaned = cleaned.replaceAll("[,;:()\\[\\]]+$", "").trim();
        return SKILL_ALIASES.getOrDefault(cleaned, cleaned);
    }

    public double extractYearsOfExperience(String text) {
        if (text == null || text.isBlank()) {
            return 0.0;
        }

        Matcher matcher = YEARS_EXPERIENCE_PATTERN.matcher(text);
        double maxYears = 0.0;

        while (matcher.find()) {
            try {
                double candidate = Double.parseDouble(matcher.group(1));
                if (candidate >= 0.0 && candidate <= 60.0 && candidate > maxYears) {
                    maxYears = candidate;
                }
            } catch (NumberFormatException ignored) {
                // Skip unparseable match safely
            }
        }

        return maxYears;
    }
}
