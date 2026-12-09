package com.dl2.jdbc.legacy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Reads the simple Data Loader .sdl source=target mapping format. */
public final class DataLoaderMapping {
    public record Entry(String source, String target) {
    }

    private DataLoaderMapping() {
    }

    public static List<Entry> read(Path mappingFile) throws IOException {
        List<Entry> entries = new ArrayList<>();
        for (String line : Files.readAllLines(mappingFile, StandardCharsets.UTF_8)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int eq = trimmed.indexOf('=');
            if (eq <= 0 || eq == trimmed.length() - 1) {
                throw new IllegalArgumentException("Invalid mapping line: " + trimmed);
            }
            String source = trimmed.substring(0, eq).trim();
            String target = trimmed.substring(eq + 1).trim();
            validateIdentifier(source, "mapping source");
            validateIdentifier(target, "mapping target");
            entries.add(new Entry(source, target));
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("Mapping file has no entries: " + mappingFile);
        }
        return entries;
    }

    public static List<String> targetColumns(List<Entry> entries) {
        Set<String> columns = new LinkedHashSet<>();
        for (Entry entry : entries) {
            columns.add(entry.target());
        }
        return List.copyOf(columns);
    }

    public static void validateIdentifier(String value, String label) {
        if (value == null || !value.matches("[A-Za-z_][A-Za-z0-9_$]*")) {
            throw new IllegalArgumentException("Invalid " + label + " identifier: " + value);
        }
    }
}
