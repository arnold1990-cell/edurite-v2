package com.edurite.ai.university;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import static org.assertj.core.api.Assertions.assertThat;

class UniversityRegistryBindingTest {
    @Test
    void accessorsRemainAvailableForSpringConfigurationBinding() {
        var source = new MapConfigurationPropertySource(Map.of(
                "edurite.university.crawl.max-crawl-depth", "3",
                "edurite.university.crawl.max-fetched-pages-per-university", "8",
                "edurite.university.registry[0].university-name", "Binding fixture",
                "edurite.university.registry[0].base-domain", "fixture.ac.za",
                "edurite.university.registry[0].qualification-levels-supported[0]", "postgraduate",
                "edurite.university.registry[0].crawling-permitted", "false",
                "edurite.university.registry[0].province", "Gauteng"));
        var properties = new Binder(source).bind("edurite.university", Bindable.of(UniversityRegistryProperties.class)).get();
        assertThat(properties.getCrawl().getMaxCrawlDepth()).isEqualTo(3);
        assertThat(properties.getCrawl().getMaxFetchedPagesPerUniversity()).isEqualTo(8);
        var entry = properties.getRegistry().getFirst();
        assertThat(entry.getQualificationLevelsSupported()).containsExactly("postgraduate");
        assertThat(entry.getProvince()).isEqualTo("Gauteng");
        assertThat(entry.isCrawlingPermitted()).isFalse();
    }

    @Test
    void realConfigurationRetainsBotswanaAndZimbabweAlongsideAll26PublicUniversities() throws java.io.IOException {
        var source = new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml")).getFirst();
        var properties = new Binder(ConfigurationPropertySources.from(source))
                .bind("edurite.university", Bindable.of(UniversityRegistryProperties.class)).get();
        var registry = new UniversitySourceRegistryService(properties, new UniversityUrlNormalizer());
        registry.logRegistryStatus();
        var publicUniversities = registry.getActiveUniversities().stream()
                .filter(e -> "PUBLIC_ESTABLISHED".equals(e.getRegistrationStatus())).toList();
        assertThat(publicUniversities).hasSize(26);
        assertThat(publicUniversities).allSatisfy(e -> {
            assertThat(e.getRegistrySourceUrl()).isEqualTo(GovernmentUniversityDirectoryService.PUBLIC_SOURCE);
            assertThat(registry.isAllowedUrlForUniversity(e.getUniversityName(), e.getOfficialWebsite())).isTrue();
        });
        for (var name : List.of("University of Botswana", "Botswana International University of Science and Technology",
                "University of Zimbabwe", "National University of Science and Technology")) {
            var entry = registry.getActiveUniversities().stream().filter(e -> name.equals(e.getUniversityName())).findFirst().orElseThrow();
            assertThat(entry.getSeedUrls()).isNotEmpty().allMatch(url -> registry.isAllowedUrlForUniversity(name, url));
        }
    }
}
