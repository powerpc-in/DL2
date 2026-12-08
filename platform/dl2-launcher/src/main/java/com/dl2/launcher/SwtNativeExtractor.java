package com.dl2.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Extracts SWT's Windows native DLLs into the per-session temp tree. This
 * avoids relying on a writable user.home and prevents native extraction into
 * the read-only installation directory.
 */
final class SwtNativeExtractor {
    private SwtNativeExtractor() {
    }

    static Path extract(Path swtJar, Path targetDir) throws IOException {
        Files.createDirectories(targetDir);
        try (JarFile jar = new JarFile(swtJar.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.toLowerCase().endsWith(".dll")) {
                    continue;
                }
                Path output = targetDir.resolve(Path.of(name).getFileName().toString());
                try (InputStream in = jar.getInputStream(entry)) {
                    Files.copy(in, output, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        return targetDir;
    }
}
