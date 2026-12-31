package io.github.michaldoroz7.bootcheck.loader;

import io.github.michaldoroz7.bootcheck.model.DependencyCoordinate;
import io.github.michaldoroz7.bootcheck.model.ProjectModel;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;

/**
 * Reads a Maven project into a {@link ProjectModel}.
 *
 * <p>Only the project's own {@code pom.xml} is read: no parent POMs are
 * resolved and no network access happens. Property placeholders such as
 * {@code ${spring-boot.version}} are resolved against the pom's own
 * {@code <properties>} section. A {@code Dockerfile} (or
 * {@code Dockerfile.*}) in the project root is parsed into the model via
 * {@link DockerfileLoader}, and {@code application*.yml} /
 * {@code application*.properties} under {@code src/main/resources} via
 * {@link ApplicationConfigLoader}; their absence is not an error.
 */
public final class ProjectLoader {

    private static final String POM_FILE_NAME = "pom.xml";
    private static final String SPRING_BOOT_GROUP_ID = "org.springframework.boot";
    private static final String STARTER_PARENT_ARTIFACT_ID = "spring-boot-starter-parent";
    private static final String DEPENDENCIES_BOM_ARTIFACT_ID = "spring-boot-dependencies";
    private static final Pattern PROPERTY_PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");
    private static final int MAX_RESOLUTION_PASSES = 10;

    private ProjectLoader() {
    }

    /**
     * Loads the Maven project at the given path.
     *
     * @param path project directory containing a {@code pom.xml}, or the
     *             {@code pom.xml} file itself
     * @return the project model, or empty when no {@code pom.xml} exists at
     *         the path (not a Maven project)
     * @throws IOException when the pom exists but cannot be read or parsed,
     *                     or a Dockerfile or configuration file exists but
     *                     cannot be read or parsed
     */
    public static Optional<ProjectModel> load(Path path) throws IOException {
        Path pomFile = Files.isDirectory(path) ? path.resolve(POM_FILE_NAME) : path;
        if (!Files.isRegularFile(pomFile)) {
            return Optional.empty();
        }
        Model model = readPom(pomFile);
        Path root = pomFile.toAbsolutePath().getParent();
        return Optional.of(new ProjectModel(
                root,
                detectSpringBootVersion(model),
                declaredDependencies(model),
                DockerfileLoader.load(root),
                ApplicationConfigLoader.load(root)));
    }

    private static Model readPom(Path pomFile) throws IOException {
        try (Reader reader = Files.newBufferedReader(pomFile, StandardCharsets.UTF_8)) {
            return new MavenXpp3Reader().read(reader);
        } catch (XmlPullParserException e) {
            throw new IOException("Failed to parse " + pomFile + ": " + e.getMessage(), e);
        }
    }

    private static Optional<String> detectSpringBootVersion(Model model) {
        Parent parent = model.getParent();
        if (parent != null
                && SPRING_BOOT_GROUP_ID.equals(parent.getGroupId())
                && STARTER_PARENT_ARTIFACT_ID.equals(parent.getArtifactId())) {
            return resolve(parent.getVersion(), model);
        }
        if (model.getDependencyManagement() != null) {
            for (Dependency dependency : model.getDependencyManagement().getDependencies()) {
                if (SPRING_BOOT_GROUP_ID.equals(dependency.getGroupId())
                        && DEPENDENCIES_BOM_ARTIFACT_ID.equals(dependency.getArtifactId())) {
                    return resolve(dependency.getVersion(), model);
                }
            }
        }
        return Optional.empty();
    }

    private static List<DependencyCoordinate> declaredDependencies(Model model) {
        List<DependencyCoordinate> dependencies = new ArrayList<>();
        for (Dependency dependency : model.getDependencies()) {
            Optional<String> groupId = resolve(dependency.getGroupId(), model);
            Optional<String> artifactId = resolve(dependency.getArtifactId(), model);
            if (groupId.isPresent() && artifactId.isPresent()) {
                dependencies.add(new DependencyCoordinate(groupId.get(), artifactId.get()));
            }
        }
        return dependencies;
    }

    /**
     * Resolves {@code ${...}} placeholders against the pom's own properties
     * (plus {@code project.*} coordinates). Returns empty when the value is
     * missing or still contains an unresolvable placeholder, so callers never
     * see a raw {@code ${...}} string as a version or coordinate.
     */
    private static Optional<String> resolve(String value, Model model) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        String resolved = value.strip();
        for (int pass = 0; pass < MAX_RESOLUTION_PASSES; pass++) {
            Matcher matcher = PROPERTY_PLACEHOLDER.matcher(resolved);
            if (!matcher.find()) {
                return Optional.of(resolved);
            }
            StringBuilder next = new StringBuilder();
            boolean replaced = false;
            do {
                String propertyValue = propertyValue(matcher.group(1).strip(), model);
                if (propertyValue != null) {
                    matcher.appendReplacement(next, Matcher.quoteReplacement(propertyValue.strip()));
                    replaced = true;
                }
            } while (matcher.find());
            if (!replaced) {
                return Optional.empty();
            }
            matcher.appendTail(next);
            resolved = next.toString();
        }
        return PROPERTY_PLACEHOLDER.matcher(resolved).find() ? Optional.empty() : Optional.of(resolved);
    }

    private static String propertyValue(String name, Model model) {
        Properties properties = model.getProperties();
        if (properties != null && properties.getProperty(name) != null) {
            return properties.getProperty(name);
        }
        return switch (name) {
            case "project.groupId", "pom.groupId" ->
                model.getGroupId() != null ? model.getGroupId()
                        : model.getParent() != null ? model.getParent().getGroupId() : null;
            case "project.artifactId", "pom.artifactId" -> model.getArtifactId();
            case "project.version", "pom.version" ->
                model.getVersion() != null ? model.getVersion()
                        : model.getParent() != null ? model.getParent().getVersion() : null;
            default -> null;
        };
    }
}
