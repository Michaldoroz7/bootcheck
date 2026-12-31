package io.github.michaldoroz7.bootcheck.model;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * One flattened configuration key from an {@code application*.yml} /
 * {@code application*.yaml} / {@code application*.properties} file.
 *
 * <p>Keys are dotted regardless of the source format
 * ({@code management.endpoints.web.exposure.include}); list values use
 * index notation ({@code spring.profiles.active[0]}). Values are kept
 * exactly as written: {@code ${...}} placeholders are not resolved, so a
 * rule can tell a literal secret from a placeholder.
 *
 * @param key        flattened dotted key, never blank
 * @param value      value as written, empty when the key has no value
 *                   (for example {@code key:} in YAML)
 * @param sourceFile file the entry was read from
 * @param profile    profile the entry belongs to, from the file name
 *                   ({@code application-prod.yml} gives {@code prod}) or
 *                   from {@code spring.config.activate.on-profile} in a
 *                   multi-document YAML file; empty for entries that
 *                   apply to every profile
 */
public record ConfigEntry(String key, String value, Path sourceFile, Optional<String> profile) {

    public ConfigEntry {
        Objects.requireNonNull(key, "key");
        if (key.isBlank()) {
            throw new IllegalArgumentException("key must not be blank");
        }
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(sourceFile, "sourceFile");
        Objects.requireNonNull(profile, "profile");
        profile.ifPresent(name -> {
            if (name.isBlank()) {
                throw new IllegalArgumentException("profile must not be blank");
            }
        });
    }
}
