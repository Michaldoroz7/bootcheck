#!/usr/bin/env sh
# Maven wrapper convenience script pointing at the locally installed Maven 3.9.16.
# Java 21 is available locally; the project plan targets Java 25 — revisit when
# GraalVM 25 / Java 25 toolchain is available on this machine.
MAVEN_CMD="$HOME/.m2/wrapper/dists/apache-maven-3.9.16-bin/5grr65jo27hi51sujmtcldfovl/apache-maven-3.9.16/bin/mvn"
if [ ! -x "$MAVEN_CMD" ]; then
    echo "Maven not found at $MAVEN_CMD" >&2
    exit 1
fi
exec "$MAVEN_CMD" "$@"
