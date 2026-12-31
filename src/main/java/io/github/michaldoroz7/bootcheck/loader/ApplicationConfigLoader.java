package io.github.michaldoroz7.bootcheck.loader;

import io.github.michaldoroz7.bootcheck.model.ApplicationConfig;
import io.github.michaldoroz7.bootcheck.model.ConfigEntry;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;

/**
 * Loads {@code application*.yml}, {@code application*.yaml} and
 * {@code application*.properties} from {@code src/main/resources} into
 * flattened {@link ConfigEntry} records.
 *
 * <p>YAML is parsed with SnakeYAML Engine, including multi-document
 * files; a document's profile comes from
 * {@code spring.config.activate.on-profile} (the pre-Boot-2.4
 * {@code spring.profiles} is honoured as a fallback), falling back to
 * the profile in the file name. Properties files are read with
 * {@link Properties} as UTF-8. Values are kept raw: {@code ${...}}
 * placeholders are never resolved. A project without
 * {@code src/main/resources} or without application files yields an
 * empty config, not an error.
 */
public final class ApplicationConfigLoader {

    private static final Path RESOURCES_DIR = Path.of("src", "main", "resources");
    private static final Pattern CONFIG_FILE_NAME =
            Pattern.compile("application(?:-(.+))?\\.(yml|yaml|properties)");
    private static final String ON_PROFILE_KEY = "spring.config.activate.on-profile";
    private static final String LEGACY_PROFILES_KEY = "spring.profiles";

    private ApplicationConfigLoader() {
    }

    /**
     * Loads the application configuration of the project at {@code root}.
     *
     * @throws IOException when a configuration file exists but cannot be
     *                     read or parsed; the message names the file
     */
    public static ApplicationConfig load(Path root) throws IOException {
        Path resources = root.resolve(RESOURCES_DIR);
        if (!Files.isDirectory(resources)) {
            return ApplicationConfig.empty();
        }
        List<Path> files;
        try (Stream<Path> stream = Files.list(resources)) {
            files = stream
                    .filter(Files::isRegularFile)
                    .filter(file -> CONFIG_FILE_NAME.matcher(file.getFileName().toString()).matches())
                    .sorted(Comparator
                            .comparing((Path file) -> profileFromFileName(file).isPresent())
                            .thenComparing(file -> file.getFileName().toString()))
                    .toList();
        }
        List<ConfigEntry> entries = new ArrayList<>();
        for (Path file : files) {
            if (file.getFileName().toString().endsWith(".properties")) {
                entries.addAll(readProperties(file));
            } else {
                entries.addAll(readYaml(file));
            }
        }
        return new ApplicationConfig(entries);
    }

    private static Optional<String> profileFromFileName(Path file) {
        Matcher matcher = CONFIG_FILE_NAME.matcher(file.getFileName().toString());
        return matcher.matches() ? Optional.ofNullable(matcher.group(1)) : Optional.empty();
    }

    private static List<ConfigEntry> readProperties(Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IllegalArgumentException e) {
            throw new IOException("Failed to parse " + file + ": " + e.getMessage(), e);
        }
        Optional<String> profile = profileFromFileName(file);
        return properties.stringPropertyNames().stream()
                .sorted()
                .map(key -> new ConfigEntry(key, properties.getProperty(key), file, profile))
                .toList();
    }

    private static List<ConfigEntry> readYaml(Path file) throws IOException {
        List<ConfigEntry> entries = new ArrayList<>();
        Load load = new Load(LoadSettings.builder().build());
        try (InputStream input = Files.newInputStream(file)) {
            for (Object document : load.loadAllFromInputStream(input)) {
                if (document == null) {
                    continue;
                }
                if (!(document instanceof Map<?, ?> map)) {
                    throw new IOException("Failed to parse " + file
                            + ": expected a mapping at the top level of each YAML document");
                }
                List<ConfigEntry> flattened = new ArrayList<>();
                flatten("", map, file, profileFromFileName(file), flattened);
                Optional<String> documentProfile = documentProfile(flattened);
                if (documentProfile.isPresent()) {
                    flattened.replaceAll(entry -> new ConfigEntry(
                            entry.key(), entry.value(), entry.sourceFile(), documentProfile));
                }
                entries.addAll(flattened);
            }
        } catch (YamlEngineException e) {
            throw new IOException("Failed to parse " + file + ": " + e.getMessage(), e);
        }
        return entries;
    }

    /** Profile declared inside one YAML document, if any. */
    private static Optional<String> documentProfile(List<ConfigEntry> documentEntries) {
        for (String key : List.of(ON_PROFILE_KEY, LEGACY_PROFILES_KEY)) {
            for (ConfigEntry entry : documentEntries) {
                if (entry.key().equals(key) && !entry.value().isBlank()) {
                    return Optional.of(entry.value().strip());
                }
            }
        }
        return Optional.empty();
    }

    private static void flatten(
            String prefix, Object node, Path file, Optional<String> profile, List<ConfigEntry> out) {
        switch (node) {
            case Map<?, ?> map -> {
                if (map.isEmpty() && !prefix.isEmpty()) {
                    out.add(new ConfigEntry(prefix, "", file, profile));
                }
                map.forEach((key, value) -> flatten(
                        prefix.isEmpty() ? String.valueOf(key) : prefix + "." + key, value, file, profile, out));
            }
            case List<?> list -> {
                if (list.isEmpty()) {
                    out.add(new ConfigEntry(prefix, "", file, profile));
                }
                for (int i = 0; i < list.size(); i++) {
                    flatten(prefix + "[" + i + "]", list.get(i), file, profile, out);
                }
            }
            case null -> out.add(new ConfigEntry(prefix, "", file, profile));
            default -> out.add(new ConfigEntry(prefix, String.valueOf(node), file, profile));
        }
    }
}
