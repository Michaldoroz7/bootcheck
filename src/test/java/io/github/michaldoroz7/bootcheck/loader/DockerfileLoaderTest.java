package io.github.michaldoroz7.bootcheck.loader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.michaldoroz7.bootcheck.model.DockerStage;
import io.github.michaldoroz7.bootcheck.model.DockerfileModel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DockerfileLoaderTest {

    private static DockerfileModel load(Path dir, String fileName, String content) throws Exception {
        Files.writeString(dir.resolve(fileName), content);
        return DockerfileLoader.load(dir).orElseThrow();
    }

    @Test
    void parsesSingleStage(@TempDir Path dir) throws Exception {
        DockerfileModel model = load(dir, "Dockerfile", """
                FROM eclipse-temurin:21-jre
                WORKDIR /app
                COPY target/app.jar app.jar
                USER appuser
                ENTRYPOINT ["java", "-jar", "app.jar"]
                """);

        assertThat(model.stages()).hasSize(1);
        DockerStage stage = model.finalStage().orElseThrow();
        assertThat(stage.baseImage()).isEqualTo("eclipse-temurin");
        assertThat(stage.tag()).contains("21-jre");
        assertThat(stage.digest()).isEmpty();
        assertThat(stage.alias()).isEmpty();
        assertThat(stage.lineNumber()).isEqualTo(1);
        assertThat(stage.lastUser().orElseThrow().arguments()).isEqualTo("appuser");
        assertThat(stage.instructions("COPY")).hasSize(1);
        // WORKDIR is not a kept instruction.
        assertThat(stage.instructions()).extracting(i -> i.keyword())
                .containsExactly("COPY", "USER", "ENTRYPOINT");
    }

    @Test
    void parsesMultiStageWithAliasPlatformAndDigest(@TempDir Path dir) throws Exception {
        DockerfileModel model = load(dir, "Dockerfile", """
                FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
                COPY . .
                FROM eclipse-temurin:21-jre@sha256:abc123 AS runtime
                COPY --from=build /app/target/app.jar app.jar
                USER 10001
                """);

        assertThat(model.stages()).hasSize(2);
        DockerStage build = model.stages().get(0);
        assertThat(build.baseImage()).isEqualTo("maven");
        assertThat(build.tag()).contains("3.9-eclipse-temurin-21");
        assertThat(build.alias()).contains("build");
        assertThat(build.lastUser()).isEmpty();

        DockerStage runtime = model.finalStage().orElseThrow();
        assertThat(runtime.baseImage()).isEqualTo("eclipse-temurin");
        assertThat(runtime.tag()).contains("21-jre");
        assertThat(runtime.digest()).contains("sha256:abc123");
        assertThat(runtime.alias()).contains("runtime");
        assertThat(runtime.lineNumber()).isEqualTo(3);
        assertThat(runtime.lastUser().orElseThrow().arguments()).isEqualTo("10001");
    }

    @Test
    void registryPortIsNotATagAndMissingTagStaysEmpty(@TempDir Path dir) throws Exception {
        DockerfileModel model = load(dir, "Dockerfile", "FROM localhost:5000/my-app\n");

        DockerStage stage = model.finalStage().orElseThrow();
        assertThat(stage.baseImage()).isEqualTo("localhost:5000/my-app");
        assertThat(stage.tag()).isEmpty();
    }

    @Test
    void handlesContinuationsCommentsAndBlankLines(@TempDir Path dir) throws Exception {
        DockerfileModel model = load(dir, "Dockerfile", """
                # syntax=docker/dockerfile:1

                FROM eclipse-temurin:21-jre
                # run as a non-root user
                COPY --from=build \\
                    /app/target/app.jar \\
                    # the jar
                    app.jar
                USER appuser
                """);

        DockerStage stage = model.finalStage().orElseThrow();
        assertThat(stage.instructions("COPY")).hasSize(1);
        assertThat(stage.instructions("COPY").get(0).arguments())
                .isEqualTo("--from=build /app/target/app.jar app.jar");
        assertThat(stage.instructions("COPY").get(0).lineNumber()).isEqualTo(5);
        assertThat(stage.lastUser().orElseThrow().lineNumber()).isEqualTo(9);
    }

    @Test
    void entrypointExecAndShellForms(@TempDir Path dir) throws Exception {
        DockerfileModel exec = load(dir, "Dockerfile",
                "FROM eclipse-temurin:21-jre\nENTRYPOINT [\"java\", \"-jar\", \"app.jar\"]\n");
        assertThat(exec.finalStage().orElseThrow().entrypoint().orElseThrow().execForm())
                .contains(java.util.List.of("java", "-jar", "app.jar"));

        DockerfileModel shell = load(dir, "Dockerfile",
                "FROM eclipse-temurin:21-jre\nENTRYPOINT java -jar app.jar\n");
        assertThat(shell.finalStage().orElseThrow().entrypoint().orElseThrow().execForm()).isEmpty();
        assertThat(shell.finalStage().orElseThrow().entrypoint().orElseThrow().arguments())
                .isEqualTo("java -jar app.jar");
    }

    @Test
    void envBothFormsWithQuotedValuesAndLaterWins(@TempDir Path dir) throws Exception {
        DockerfileModel model = load(dir, "Dockerfile", """
                FROM eclipse-temurin:21-jre
                ENV JAVA_OPTS="-Xmx512m -XX:+UseG1GC" SPRING_PROFILES_ACTIVE=prod
                ENV APP_HOME /opt/my app
                ENV SPRING_PROFILES_ACTIVE=staging
                """);

        assertThat(model.finalStage().orElseThrow().environment())
                .containsEntry("JAVA_OPTS", "-Xmx512m -XX:+UseG1GC")
                .containsEntry("SPRING_PROFILES_ACTIVE", "staging")
                .containsEntry("APP_HOME", "/opt/my app");
    }

    @Test
    void keywordsAreCaseInsensitiveAndLastUserWins(@TempDir Path dir) throws Exception {
        DockerfileModel model = load(dir, "Dockerfile", """
                from eclipse-temurin:21-jre as runtime
                user root
                User appuser
                """);

        DockerStage stage = model.finalStage().orElseThrow();
        assertThat(stage.alias()).contains("runtime");
        assertThat(stage.lastUser().orElseThrow().arguments()).isEqualTo("appuser");
    }

    @Test
    void missingDockerfileIsEmptyNotAnError(@TempDir Path dir) throws Exception {
        assertThat(DockerfileLoader.load(dir)).isEmpty();
        assertThat(DockerfileLoader.load(dir.resolve("does-not-exist"))).isEmpty();
    }

    @Test
    void findsDockerfileSuffixAndPrefersPlainDockerfile(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("Dockerfile.dev"), "FROM eclipse-temurin:21-jdk\n");
        Optional<DockerfileModel> devOnly = DockerfileLoader.load(dir);
        assertThat(devOnly).isPresent();
        assertThat(devOnly.get().file().getFileName().toString()).isEqualTo("Dockerfile.dev");
        assertThat(devOnly.get().finalStage().orElseThrow().tag()).contains("21-jdk");

        Files.writeString(dir.resolve("Dockerfile"), "FROM eclipse-temurin:21-jre\n");
        assertThat(DockerfileLoader.load(dir).orElseThrow().file().getFileName().toString())
                .isEqualTo("Dockerfile");
    }

    @Test
    void instructionsBeforeFirstFromAreIgnored(@TempDir Path dir) throws Exception {
        DockerfileModel model = load(dir, "Dockerfile", """
                ARG TAG=21-jre
                FROM eclipse-temurin:${TAG}
                USER appuser
                """);

        assertThat(model.stages()).hasSize(1);
        // ARG substitution is out of scope: the placeholder is kept raw.
        assertThat(model.finalStage().orElseThrow().tag()).contains("${TAG}");
    }

    @Test
    void modelListsAreImmutable(@TempDir Path dir) throws Exception {
        DockerfileModel model = load(dir, "Dockerfile", "FROM eclipse-temurin:21-jre\nUSER appuser\n");

        assertThatThrownBy(() -> model.stages().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> model.finalStage().orElseThrow().instructions().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
