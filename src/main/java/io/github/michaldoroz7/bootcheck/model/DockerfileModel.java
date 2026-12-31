package io.github.michaldoroz7.bootcheck.model;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Structured view of a project's Dockerfile, read by the Dockerfile loader.
 * Container rules read this model instead of parsing the file themselves.
 *
 * @param file   the Dockerfile that was read ({@code Dockerfile} or
 *               {@code Dockerfile.*} in the project root)
 * @param stages build stages in file order; the last stage is the image
 *               that actually runs
 */
public record DockerfileModel(Path file, List<DockerStage> stages) {

    public DockerfileModel {
        Objects.requireNonNull(file, "file");
        stages = List.copyOf(Objects.requireNonNull(stages, "stages"));
    }

    /** The final stage, whose image is the one that runs. */
    public Optional<DockerStage> finalStage() {
        return stages.isEmpty() ? Optional.empty() : Optional.of(stages.getLast());
    }
}
