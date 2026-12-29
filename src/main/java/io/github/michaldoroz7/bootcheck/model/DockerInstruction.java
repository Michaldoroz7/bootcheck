package io.github.michaldoroz7.bootcheck.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One Dockerfile instruction, for example {@code USER appuser}.
 *
 * @param keyword     instruction name, upper case ({@code FROM}, {@code USER},
 *                    {@code COPY}, {@code ENTRYPOINT} or {@code ENV})
 * @param arguments   the rest of the logical line, with line continuations
 *                    already joined; {@code ${...}} placeholders are kept raw
 * @param lineNumber  1-based line where the instruction starts, for findings
 */
public record DockerInstruction(String keyword, String arguments, int lineNumber) {

    public DockerInstruction {
        Objects.requireNonNull(keyword, "keyword");
        Objects.requireNonNull(arguments, "arguments");
    }

    /**
     * The exec (JSON array) form of the arguments, for example
     * {@code ENTRYPOINT ["java", "-jar", "app.jar"]}. Empty when the
     * instruction uses the shell form or the array cannot be read.
     */
    public Optional<List<String>> execForm() {
        String trimmed = arguments.strip();
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
            return Optional.empty();
        }
        List<String> values = new ArrayList<>();
        StringBuilder current = null;
        boolean escaped = false;
        for (int i = 1; i < trimmed.length() - 1; i++) {
            char c = trimmed.charAt(i);
            if (current == null) {
                if (c == '"') {
                    current = new StringBuilder();
                } else if (c != ',' && !Character.isWhitespace(c)) {
                    return Optional.empty();
                }
            } else if (escaped) {
                current.append(c);
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                values.add(current.toString());
                current = null;
            } else {
                current.append(c);
            }
        }
        return current == null ? Optional.of(List.copyOf(values)) : Optional.empty();
    }
}
