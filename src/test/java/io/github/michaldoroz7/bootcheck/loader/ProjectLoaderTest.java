package io.github.michaldoroz7.bootcheck.loader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.michaldoroz7.bootcheck.model.DependencyCoordinate;
import io.github.michaldoroz7.bootcheck.model.ProjectModel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProjectLoaderTest {

    private static Path fixture(String name) throws Exception {
        return Path.of(ProjectLoaderTest.class.getResource("/fixtures/" + name).toURI());
    }

    @Test
    void detectsBootVersionFromStarterParent() throws Exception {
        Optional<ProjectModel> project = ProjectLoader.load(fixture("parent-boot3"));

        assertThat(project).isPresent();
        assertThat(project.get().springBootVersion()).contains("3.5.7");
        assertThat(project.get().dependencies()).containsExactly(
            new DependencyCoordinate("org.springframework.boot", "spring-boot-starter-web"),
            new DependencyCoordinate("org.springframework.boot", "spring-boot-starter-actuator"));
    }

    @Test
    void detectsBootVersionFromDependenciesBomWithPropertyPlaceholder() throws Exception {
        Optional<ProjectModel> project = ProjectLoader.load(fixture("bom-boot4"));

        assertThat(project).isPresent();
        assertThat(project.get().springBootVersion()).contains("4.0.1");
        assertThat(project.get().dependencies()).containsExactly(
            new DependencyCoordinate("org.springframework.boot", "spring-boot-starter-web"),
            new DependencyCoordinate("com.example", "shared-lib"));
    }

    @Test
    void nonBootProjectHasNoBootVersion() throws Exception {
        Optional<ProjectModel> project = ProjectLoader.load(fixture("non-boot"));

        assertThat(project).isPresent();
        assertThat(project.get().springBootVersion()).isEmpty();
        assertThat(project.get().dependencies())
            .containsExactly(new DependencyCoordinate("com.google.guava", "guava"));
    }

    @Test
    void missingPomReturnsEmpty(@TempDir Path emptyDir) throws Exception {
        assertThat(ProjectLoader.load(emptyDir)).isEmpty();
        assertThat(ProjectLoader.load(emptyDir.resolve("does-not-exist"))).isEmpty();
    }

    @Test
    void acceptsPomFilePathDirectly() throws Exception {
        Optional<ProjectModel> project = ProjectLoader.load(fixture("parent-boot3").resolve("pom.xml"));

        assertThat(project).isPresent();
        assertThat(project.get().springBootVersion()).contains("3.5.7");
        assertThat(project.get().root()).isEqualTo(fixture("parent-boot3"));
    }

    @Test
    void malformedPomThrowsIOException(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("pom.xml"), "<project><unclosed>");

        assertThatThrownBy(() -> ProjectLoader.load(dir)).isInstanceOf(IOException.class);
    }

    @Test
    void dependenciesListIsImmutable() throws Exception {
        ProjectModel project = ProjectLoader.load(fixture("non-boot")).orElseThrow();

        assertThatThrownBy(() -> project.dependencies().add(new DependencyCoordinate("a", "b")))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}
