package io.github.michaldoroz7.bootcheck.model;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable view of the scanned project, as read from its {@code pom.xml},
 * its {@code application*.yml}/{@code .properties} files and, when
 * present, its Dockerfile. Rules read this model instead of parsing
 * build files themselves.
 *
 * @param root              directory containing the {@code pom.xml}
 * @param springBootVersion detected Spring Boot version, empty when the
 *                          project does not use Spring Boot or the version
 *                          could not be determined from the pom alone
 * @param dependencies      dependencies declared in the pom, in declaration
 *                          order; transitive dependencies are not included
 * @param dockerfile        parsed Dockerfile from the project root, empty
 *                          when the project has no {@code Dockerfile} (or
 *                          {@code Dockerfile.*}) next to its pom
 * @param config            flattened application configuration from
 *                          {@code src/main/resources}, empty when the
 *                          project has no application files
 */
public record ProjectModel(
        Path root,
        Optional<String> springBootVersion,
        List<DependencyCoordinate> dependencies,
        Optional<DockerfileModel> dockerfile,
        ApplicationConfig config) {

    public ProjectModel {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(springBootVersion, "springBootVersion");
        dependencies = List.copyOf(Objects.requireNonNull(dependencies, "dependencies"));
        Objects.requireNonNull(dockerfile, "dockerfile");
        Objects.requireNonNull(config, "config");
    }

    /** Project without a Dockerfile or config; see the canonical constructor. */
    public ProjectModel(Path root, Optional<String> springBootVersion, List<DependencyCoordinate> dependencies) {
        this(root, springBootVersion, dependencies, Optional.empty(), ApplicationConfig.empty());
    }

    /** Project without config; see the canonical constructor. */
    public ProjectModel(
            Path root,
            Optional<String> springBootVersion,
            List<DependencyCoordinate> dependencies,
            Optional<DockerfileModel> dockerfile) {
        this(root, springBootVersion, dependencies, dockerfile, ApplicationConfig.empty());
    }
}
