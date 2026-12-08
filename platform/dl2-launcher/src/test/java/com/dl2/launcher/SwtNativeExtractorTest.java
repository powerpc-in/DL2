package com.dl2.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SwtNativeExtractorTest {
    @TempDir
    Path tempDir;

    @Test
    void extractsDllsIntoSessionTemp() throws Exception {
        Path jarPath = tempDir.resolve("swt-test.jar");
        byte[] content = new byte[]{1, 2, 3, 4};
        try (OutputStream out = Files.newOutputStream(jarPath);
             JarOutputStream jar = new JarOutputStream(out)) {
            jar.putNextEntry(new JarEntry("swt-win32-1.dll"));
            jar.write(content);
            jar.closeEntry();
            jar.putNextEntry(new JarEntry("readme.txt"));
            jar.write("ignored".getBytes());
            jar.closeEntry();
        }

        Path target = tempDir.resolve("native");
        SwtNativeExtractor.extract(jarPath, target);

        Path dll = target.resolve("swt-win32-1.dll");
        assertTrue(Files.exists(dll));
        assertArrayEquals(content, Files.readAllBytes(dll));
    }
}
