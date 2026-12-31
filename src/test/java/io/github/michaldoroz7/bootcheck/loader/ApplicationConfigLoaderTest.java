package io.github.michaldoroz7.bootcheck.loader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import io.github.michaldoroz7.bootcheck.model.ApplicationConfig;
import io.github.michaldoroz7.bootcheck.model.ConfigEntry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApplicationConfigLoaderTest {

    private static Path resources(Path root) throws Exception {
        return Files.createDirectories(root.resolve("src/main/resources"));
    }

    private static ApplicationConfig load(Path root, String fileName, String content) throws Exception {
        Files.writeString(resources(root).resolve(fileName), content);
        return ApplicationConfigLoader.load(root);
    }

    @Test
    void flattensYamlToDottedKeys(@TempDir Path root) throws Exception {
        ApplicationConfig config = load(root, "application.yml", """
                server:
                  port: 8080
                  shutdown: graceful
                management:
                  endpoints:
                    web:
                      exposure:
                        include: health,info
                spring:
                  datasource:
                    password: ${DB_PASSWORD}
                  profiles:
                    active:
                      - prod
                      - eu
                feature:
                  enabled: true
                  note:
                """);

        assertThat(config.values("server.port")).containsExactly("8080");
        assertThat(config.values("server.shutdown")).containsExactly("graceful");
        assertThat(config.values("management.endpoints.web.exposure.include")).containsExactly("health,info");
        // Placeholders are kept raw, never resolved.
        assertThat(config.values("spring.datasource.password")).containsExactly("${DB_PASSWORD}");
        assertThat(config.values("spring.profiles.active[0]")).containsExactly("prod");
        assertThat(config.values("spring.profiles.active[1]")).containsExactly("eu");
        assertThat(config.values("feature.enabled")).containsExactly("true");
        assertThat(config.values("feature.note")).containsExactly("");
        assertThat(config.profiles()).isEmpty();
        assertThat(config.entries()).allSatisfy(entry -> {
            assertThat(entry.profile()).isEmpty();
            assertThat(entry.sourceFile().getFileName().toString()).isEqualTo("application.yml");
        });
    }

    @Test
    void readsPropertiesWithProfileFromFileName(@TempDir Path root) throws Exception {
        ApplicationConfig config = load(root, "application-prod.properties", """
                server.shutdown=immediate
                management.endpoints.web.exposure.include=*
                spring.datasource.password=${DB_PASSWORD}
                """);

        assertThat(config.values("server.shutdown")).containsExactly("immediate");
        assertThat(config.values("management.endpoints.web.exposure.include")).containsExactly("*");
        assertThat(config.values("spring.datasource.password")).containsExactly("${DB_PASSWORD}");
        assertThat(config.profiles()).containsExactly("prod");
        assertThat(config.entries()).allSatisfy(entry -> {
            assertThat(entry.profile()).contains("prod");
            assertThat(entry.sourceFile().getFileName().toString())
                    .isEqualTo("application-prod.properties");
        });
    }

    @Test
    void multiDocumentYamlProfileComesFromOnProfile(@TempDir Path root) throws Exception {
        ApplicationConfig config = load(root, "application.yml", """
                server:
                  shutdown: graceful
                ---
                spring:
                  config:
                    activate:
                      on-profile: prod
                server:
                  shutdown: immediate
                """);

        assertThat(config.find("server.shutdown"))
                .extracting(ConfigEntry::value, ConfigEntry::profile)
                .containsExactly(
                        tuple("graceful", Optional.empty()),
                        tuple("immediate", Optional.of("prod")));
        assertThat(config.profiles()).containsExactly("prod");
    }

    @Test
    void baseFilesComeBeforeProfileFiles(@TempDir Path root) throws Exception {
        Path resources = resources(root);
        Files.writeString(resources.resolve("application-prod.yaml"), "server:\n  port: 9090\n");
        Files.writeString(resources.resolve("application.yml"), "server:\n  port: 8080\n");
        Files.writeString(resources.resolve("application-dev.yml"), "server:\n  port: 8081\n");

        ApplicationConfig config = ApplicationConfigLoader.load(root);

        assertThat(config.find("server.port"))
                .extracting(ConfigEntry::value)
                .containsExactly("8080", "8081", "9090");
        assertThat(config.profiles()).containsExactlyInAnyOrder("dev", "prod");
    }

    @Test
    void missingResourcesOrApplicationFilesGiveEmptyConfig(@TempDir Path root) throws Exception {
        assertThat(ApplicationConfigLoader.load(root).isEmpty()).isTrue();

        Path resources = resources(root);
        Files.writeString(resources.resolve("logback-spring.xml"), "<configuration/>");
        Files.writeString(resources.resolve("application.yml.bak"), "server:\n  port: 1\n");
        Files.writeString(resources.resolve("bootstrap.yml"), "spring:\n  application:\n    name: x\n");

        assertThat(ApplicationConfigLoader.load(root).isEmpty()).isTrue();
    }

    @Test
    void emptyYamlDocumentsAreSkipped(@TempDir Path root) throws Exception {
        ApplicationConfig config = load(root, "application.yml", """
                ---
                # only a comment
                ---
                server:
                  port: 8080
                """);

        assertThat(config.entries()).hasSize(1);
        assertThat(config.values("server.port")).containsExactly("8080");
    }

    @Test
    void malformedYamlThrowsIOExceptionNamingTheFile(@TempDir Path root) throws Exception {
        Files.writeString(resources(root).resolve("application.yml"), "server:\n\tport: [unclosed\n");

        assertThatThrownBy(() -> ApplicationConfigLoader.load(root))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("application.yml");
    }

    @Test
    void nonMappingYamlDocumentThrowsIOException(@TempDir Path root) throws Exception {
        Files.writeString(resources(root).resolve("application.yml"), "- just\n- a\n- list\n");

        assertThatThrownBy(() -> ApplicationConfigLoader.load(root))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("application.yml");
    }

    @Test
    void entriesAreImmutable(@TempDir Path root) throws Exception {
        ApplicationConfig config = load(root, "application.properties", "a.b=c\n");

        assertThatThrownBy(() -> config.entries().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(config.find("missing.key")).isEmpty();
    }
}
