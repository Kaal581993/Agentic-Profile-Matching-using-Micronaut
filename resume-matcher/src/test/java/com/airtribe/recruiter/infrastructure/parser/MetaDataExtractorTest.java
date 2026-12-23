package com.airtribe.recruiter.infrastructure.parser;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MetaDataExtractorTest {

    private final MetaDataExtractor extractor = new MetaDataExtractor();

    @Test
    void preservesSymbolsAndNormalizesAliases() {
        assertThat(extractor.normalizeSkill("C++")).isEqualTo("c++");
        assertThat(extractor.normalizeSkill("C#")).isEqualTo("c#");
        assertThat(extractor.normalizeSkill("React.js")).isEqualTo("react");
        assertThat(extractor.normalizeSkill("Node.js")).isEqualTo("nodejs");
        assertThat(extractor.normalizeSkill("Spring-Boot")).isEqualTo("spring boot");
        assertThat(extractor.normalizeSkill("K8s")).isEqualTo("kubernetes");
    }

    @Test
    void extractsDecimalYearsOfExperienceAccurately() {
        assertThat(extractor.extractYearsOfExperience("Frontend developer with 2.9 years experience.")).isEqualTo(2.9);
        assertThat(extractor.extractYearsOfExperience("Senior engineer: 3.0+ yrs in Java, 1.5 years React")).isEqualTo(3.0);
        assertThat(extractor.extractYearsOfExperience("Graduated in 2024 with no years listed")).isEqualTo(0.0);
    }

    @Test
    void sha256IsCanonicalAcrossLineEndings() {
        String a = "Alice\r\nJava 5 years\r\n";
        String b = "Alice\nJava 5 years";
        assertThat(extractor.computeSha256(a)).isEqualTo(extractor.computeSha256(b));
    }
}
