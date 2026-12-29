package io.github.michaldoroz7.bootcheck.loader;

import io.github.michaldoroz7.bootcheck.model.DockerInstruction;
import io.github.michaldoroz7.bootcheck.model.DockerStage;
import io.github.michaldoroz7.bootcheck.model.DockerfileModel;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Reads a project's Dockerfile into a {@link DockerfileModel}.
 *
 * <p>Deliberately a minimal line parser, not a full Dockerfile grammar: it
 * understands {@code FROM} (image, tag, digest, stage alias, multi-stage),
 * {@code USER}, {@code COPY}, {@code ENTRYPOINT} and {@code ENV}, plus line
 * continuations and comment lines. {@code ARG} substitution and other
 * instructions are out of scope; {@code ${...}} placeholders are kept raw.
 */
public final class DockerfileLoader {

    private static final Set<String> KEPT_INSTRUCTIONS = Set.of("USER", "COPY", "ENTRYPOINT", "ENV");

    private DockerfileLoader() {
    }

    /**
     * Loads the Dockerfile in the given project root: {@code Dockerfile}
     * when present, otherwise the first {@code Dockerfile.*} in name order.
     *
     * @return the parsed model, or empty when the project has no Dockerfile
     *         (not an error; container rules report "no Dockerfile")
     * @throws IOException when a Dockerfile exists but cannot be read
     */
    public static Optional<DockerfileModel> load(Path projectRoot) throws IOException {
        Optional<Path> dockerfile = findDockerfile(projectRoot);
        if (dockerfile.isEmpty()) {
            return Optional.empty();
        }
        List<String> lines = Files.readAllLines(dockerfile.get(), StandardCharsets.UTF_8);
        return Optional.of(new DockerfileModel(dockerfile.get(), parseStages(lines)));
    }

    private static Optional<Path> findDockerfile(Path projectRoot) throws IOException {
        if (Files.isRegularFile(projectRoot)) {
            return Optional.of(projectRoot);
        }
        Path exact = projectRoot.resolve("Dockerfile");
        if (Files.isRegularFile(exact)) {
            return Optional.of(exact);
        }
        if (!Files.isDirectory(projectRoot)) {
            return Optional.empty();
        }
        try (Stream<Path> entries = Files.list(projectRoot)) {
            return entries
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().startsWith("Dockerfile."))
                    .min(Comparator.comparing(p -> p.getFileName().toString()));
        }
    }

    private static List<DockerStage> parseStages(List<String> lines) {
        List<DockerStage> stages = new ArrayList<>();
        StageBuilder current = null;
        for (LogicalLine line : logicalLines(lines)) {
            String text = line.text().strip();
            if (text.isEmpty()) {
                continue;
            }
            int firstSpace = indexOfWhitespace(text);
            String keyword = (firstSpace < 0 ? text : text.substring(0, firstSpace))
                    .toUpperCase(Locale.ROOT);
            String arguments = firstSpace < 0 ? "" : text.substring(firstSpace).strip();
            if (keyword.equals("FROM")) {
                if (current != null) {
                    stages.add(current.build());
                }
                current = StageBuilder.from(arguments, line.lineNumber());
            } else if (current != null && KEPT_INSTRUCTIONS.contains(keyword)) {
                current.instructions.add(new DockerInstruction(keyword, arguments, line.lineNumber()));
            }
        }
        if (current != null) {
            stages.add(current.build());
        }
        return stages;
    }

    /**
     * Joins line continuations ({@code \} at end of line). Comment and blank
     * lines are dropped, including inside a continuation, as Docker does.
     * Each logical line keeps the number of the physical line it starts on.
     */
    private static List<LogicalLine> logicalLines(List<String> lines) {
        List<LogicalLine> logical = new ArrayList<>();
        StringBuilder pending = null;
        int pendingLine = 0;
        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            String stripped = raw.strip();
            if (stripped.isEmpty() || stripped.startsWith("#")) {
                continue;
            }
            boolean continues = stripped.endsWith("\\");
            String part = continues ? stripped.substring(0, stripped.length() - 1).strip() : stripped;
            if (pending == null) {
                pending = new StringBuilder(part);
                pendingLine = i + 1;
            } else {
                pending.append(' ').append(part);
            }
            if (!continues) {
                logical.add(new LogicalLine(pending.toString(), pendingLine));
                pending = null;
            }
        }
        if (pending != null) {
            logical.add(new LogicalLine(pending.toString(), pendingLine));
        }
        return logical;
    }

    private static int indexOfWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private record LogicalLine(String text, int lineNumber) {
    }

    private static final class StageBuilder {
        private final String baseImage;
        private final Optional<String> tag;
        private final Optional<String> digest;
        private final Optional<String> alias;
        private final int lineNumber;
        private final List<DockerInstruction> instructions = new ArrayList<>();

        private StageBuilder(String baseImage, Optional<String> tag, Optional<String> digest,
                Optional<String> alias, int lineNumber) {
            this.baseImage = baseImage;
            this.tag = tag;
            this.digest = digest;
            this.alias = alias;
            this.lineNumber = lineNumber;
        }

        /** Parses {@code [--platform=...] image[:tag][@digest] [AS alias]}. */
        static StageBuilder from(String arguments, int lineNumber) {
            String[] tokens = arguments.split("\\s+");
            int index = 0;
            while (index < tokens.length && tokens[index].startsWith("--")) {
                index++;
            }
            String reference = index < tokens.length ? tokens[index] : "";
            Optional<String> alias = Optional.empty();
            if (index + 2 < tokens.length && tokens[index + 1].equalsIgnoreCase("as")) {
                alias = Optional.of(tokens[index + 2]);
            }

            String digest = null;
            int at = reference.indexOf('@');
            if (at >= 0) {
                digest = reference.substring(at + 1);
                reference = reference.substring(0, at);
            }
            // A colon only starts a tag when it is after the last slash,
            // so registry ports (localhost:5000/image) are not tags.
            String tag = null;
            int colon = reference.lastIndexOf(':');
            if (colon > reference.lastIndexOf('/')) {
                tag = reference.substring(colon + 1);
                reference = reference.substring(0, colon);
            }
            return new StageBuilder(reference, Optional.ofNullable(tag),
                    Optional.ofNullable(digest), alias, lineNumber);
        }

        DockerStage build() {
            return new DockerStage(baseImage, tag, digest, alias, lineNumber, instructions);
        }
    }
}
