package io.github.michaldoroz7.bootcheck.model;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * All configuration entries found under {@code src/main/resources}, in a
 * deterministic order: profile-independent files first, then profile
 * files sorted by name, each file in document order (properties files
 * sorted by key, because {@link java.util.Properties} keeps no order).
 *
 * <p>The same key can appear several times, once per file or profile;
 * nothing is merged or overridden here. Rules decide what a repeated key
 * means for the check they implement.
 *
 * @param entries flattened entries, immutable
 */
public record ApplicationConfig(List<ConfigEntry> entries) {

    public ApplicationConfig {
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    }

    /** No configuration files found. */
    public static ApplicationConfig empty() {
        return new ApplicationConfig(List.of());
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Every entry with exactly this flattened key, in entry order. */
    public List<ConfigEntry> find(String key) {
        Objects.requireNonNull(key, "key");
        return entries.stream().filter(entry -> entry.key().equals(key)).toList();
    }

    /** Values of every entry with exactly this flattened key. */
    public List<String> values(String key) {
        return find(key).stream().map(ConfigEntry::value).toList();
    }

    /** Distinct profiles present, in the order they first appear. */
    public Set<String> profiles() {
        Set<String> profiles = new LinkedHashSet<>();
        for (ConfigEntry entry : entries) {
            entry.profile().ifPresent(profiles::add);
        }
        return Collections.unmodifiableSet(profiles);
    }
}
