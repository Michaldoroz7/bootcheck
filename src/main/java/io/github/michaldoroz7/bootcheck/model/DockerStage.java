package io.github.michaldoroz7.bootcheck.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One build stage of a Dockerfile: a {@code FROM} line and the instructions
 * that follow it, up to the next {@code FROM}.
 *
 * @param baseImage    image reference as written, without tag or digest
 *                     (for example {@code eclipse-temurin} or
 *                     {@code docker.io/library/eclipse-temurin}); may be a
 *                     previous stage alias or contain {@code ${...}}
 * @param tag          image tag, empty when none is written (Docker then
 *                     implies {@code latest})
 * @param digest       image digest after {@code @}, empty when not pinned
 * @param alias        stage name from {@code AS <alias>}, empty when unnamed
 * @param lineNumber   1-based line of the {@code FROM} instruction
 * @param instructions {@code USER}/{@code COPY}/{@code ENTRYPOINT}/{@code ENV}
 *                     instructions in this stage, in file order
 */
public record DockerStage(
        String baseImage,
        Optional<String> tag,
        Optional<String> digest,
        Optional<String> alias,
        int lineNumber,
        List<DockerInstruction> instructions) {

    public DockerStage {
        Objects.requireNonNull(baseImage, "baseImage");
        Objects.requireNonNull(tag, "tag");
        Objects.requireNonNull(digest, "digest");
        Objects.requireNonNull(alias, "alias");
        instructions = List.copyOf(Objects.requireNonNull(instructions, "instructions"));
    }

    /** Instructions with the given keyword, in file order. */
    public List<DockerInstruction> instructions(String keyword) {
        return instructions.stream().filter(i -> i.keyword().equals(keyword)).toList();
    }

    /**
     * The last {@code USER} in this stage, which is the user the container
     * runs as. Empty when the stage never sets one (Docker then uses root).
     */
    public Optional<DockerInstruction> lastUser() {
        List<DockerInstruction> users = instructions("USER");
        return users.isEmpty() ? Optional.empty() : Optional.of(users.getLast());
    }

    /** The last {@code ENTRYPOINT} in this stage, if any. */
    public Optional<DockerInstruction> entrypoint() {
        List<DockerInstruction> entrypoints = instructions("ENTRYPOINT");
        return entrypoints.isEmpty() ? Optional.empty() : Optional.of(entrypoints.getLast());
    }

    /**
     * Environment variables set by {@code ENV} in this stage, later values
     * winning. Both forms are read: {@code ENV key=value key2=value2} and the
     * legacy {@code ENV key value}. Values are kept raw, without resolving
     * {@code ${...}} placeholders.
     */
    public Map<String, String> environment() {
        Map<String, String> environment = new LinkedHashMap<>();
        for (DockerInstruction env : instructions("ENV")) {
            String arguments = env.arguments().strip();
            int firstSpace = indexOfWhitespace(arguments);
            String firstToken = firstSpace < 0 ? arguments : arguments.substring(0, firstSpace);
            if (!firstToken.contains("=")) {
                // Legacy form: ENV key value (value may contain spaces).
                if (firstSpace >= 0) {
                    environment.put(firstToken, arguments.substring(firstSpace).strip());
                }
                continue;
            }
            for (String pair : splitEnvPairs(arguments)) {
                int equals = pair.indexOf('=');
                if (equals > 0) {
                    environment.put(pair.substring(0, equals), unquote(pair.substring(equals + 1)));
                }
            }
        }
        return Map.copyOf(environment);
    }

    /** Splits {@code key=value} pairs, keeping quoted values together. */
    private static List<String> splitEnvPairs(String arguments) {
        List<String> pairs = new java.util.ArrayList<>();
        StringBuilder current = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < arguments.length(); i++) {
            char c = arguments.charAt(i);
            if (quote != 0) {
                current.append(c);
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
                current.append(c);
            } else if (Character.isWhitespace(c)) {
                if (!current.isEmpty()) {
                    pairs.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (!current.isEmpty()) {
            pairs.add(current.toString());
        }
        return pairs;
    }

    private static String unquote(String value) {
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static int indexOfWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return i;
            }
        }
        return -1;
    }
}
