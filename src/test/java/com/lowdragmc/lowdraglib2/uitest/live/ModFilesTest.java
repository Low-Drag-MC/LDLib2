package com.lowdragmc.lowdraglib2.uitest.live;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModFilesTest {

    @TempDir
    Path root;
    private long time = 1_000_000;
    private ModFiles files;

    @BeforeEach
    void setUp() throws IOException {
        write("a/B.class", "old");
        write("assets/m/x.fsh", "old");
        write("assets/m/y.fsh", "old");
        files = new ModFiles(List.of(root, root.resolve("missing")));
    }

    private void write(String path, String content) throws IOException {
        var file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        Files.setLastModifiedTime(file, FileTime.fromMillis(time += 5_000));
    }

    @Test
    void nothingChangedAtFirst() throws IOException {
        assertEquals(List.of(root.toAbsolutePath().normalize()), files.roots());
        assertTrue(files.scan().isEmpty());
    }

    @Test
    void aFileWrittenAgainWithTheSameContentDidNotChange() throws IOException {
        write("a/B.class", "old");
        write("assets/m/x.fsh", "old");
        assertTrue(files.scan().isEmpty());
    }

    @Test
    void aChangeIsReportedUntilItIsAccepted() throws IOException {
        write("a/B.class", "new");
        write("assets/m/x.fsh", "new");
        for (int i = 0; i < 2; i++) {
            var changes = files.scan();
            assertEquals(List.of("assets/m/x.fsh"), changes.resources());
            assertEquals(1, changes.classes().size());
            assertArrayEquals("old".getBytes(), changes.classes().getFirst().before());
            assertArrayEquals("new".getBytes(), changes.classes().getFirst().now());
        }
        files.accept("a/B.class");
        files.accept("assets/m/x.fsh");
        assertTrue(files.scan().isEmpty());
    }

    @Test
    void newAndDeletedFilesAreChanges() throws IOException {
        write("a/C.class", "new");
        Files.delete(root.resolve("assets/m/y.fsh"));
        var changes = files.scan();
        assertTrue(changes.classes().getFirst().isNew());
        assertEquals(List.of("assets/m/y.fsh"), changes.resources());
        files.accept("a/C.class");
        files.accept("assets/m/y.fsh");
        assertTrue(files.scan().isEmpty());
    }

    @Test
    void aClassThatIsGoneIsComparedWithWhatRunsWhenItComesBack() throws IOException {
        Files.delete(root.resolve("a/B.class"));
        for (int i = 0; i < 2; i++) {
            var gone = files.scan().gone();
            assertEquals(1, gone.size());
            assertEquals("a/B.class", gone.getFirst().path());
            assertArrayEquals("old".getBytes(), gone.getFirst().before());
        }
        write("a/B.class", "new");
        var changes = files.scan();
        assertTrue(changes.gone().isEmpty());
        assertArrayEquals("old".getBytes(), changes.classes().getFirst().before());
    }

    @Test
    void twoModsCanHaveAFileOfTheSameName(@TempDir Path other) throws IOException {
        Files.writeString(other.resolve("pack.mcmeta"), "old");
        write("pack.mcmeta", "old");
        files = new ModFiles(List.of(root, other));
        write("pack.mcmeta", "new");
        Files.writeString(other.resolve("pack.mcmeta"), "new, too");
        assertEquals(List.of("pack.mcmeta", "pack.mcmeta"), files.scan().resources());
        files.accept("pack.mcmeta");
        assertTrue(files.scan().isEmpty());
    }
}
