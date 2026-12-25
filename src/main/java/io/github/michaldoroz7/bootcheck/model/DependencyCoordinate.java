package io.github.michaldoroz7.bootcheck.model;

import java.util.Objects;

/**
 * Coordinates of a dependency declared in the project's {@code pom.xml}.
 * Only the group and artifact ids are kept; version and scope resolution is
 * left to later issues.
 */
public record DependencyCoordinate(String groupId, String artifactId) {

    public DependencyCoordinate {
        Objects.requireNonNull(groupId, "groupId");
        Objects.requireNonNull(artifactId, "artifactId");
    }

    @Override
    public String toString() {
        return groupId + ":" + artifactId;
    }
}
