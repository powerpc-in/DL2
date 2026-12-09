package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataLoaderMappingTest {
    @TempDir
    Path tempDir;

    @Test
    void readsSourceToTargetMappingsAndPreservesOrder() throws Exception {
        Path file = tempDir.resolve("r4.sdl");
        Files.writeString(file, """
                # Salesforce field = database column
                Id=ID
                Name=NAME
                External_ID__c=EXTERNAL_ID__C
                """);
        List<DataLoaderMapping.Entry> entries = DataLoaderMapping.read(file);
        assertEquals(List.of("ID", "NAME", "EXTERNAL_ID__C"),
                DataLoaderMapping.targetColumns(entries));
    }

    @Test
    void rejectsMalformedMapping() throws Exception {
        Path file = tempDir.resolve("bad.sdl");
        Files.writeString(file, "not-a-mapping");
        assertThrows(IllegalArgumentException.class, () -> DataLoaderMapping.read(file));
    }
}
