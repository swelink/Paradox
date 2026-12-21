package cc.swelink.scripting;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ScriptManager {
    private static final String EXTENSION = ".java";
    private final Path directory;
    private final List<Script> scripts = new ArrayList<>();

    public ScriptManager(Path gameDirectory) {
        directory = gameDirectory.resolve("Paradox").resolve("scripts").toAbsolutePath().normalize();
    }

    public void load() {
        for (Script script : scripts) script.unload();
        scripts.clear();
        for (Path file : files()) scripts.add(new Script(file));
        if (scripts.isEmpty()) return;
        try (var compiler = new ScriptCompiler()) {
            for (Script script : scripts) script.load(compiler);
        } catch (RuntimeException ignored) {
        }
    }

    public List<Script> scripts() {
        return List.copyOf(scripts);
    }

    private List<Path> files() {
        try {
            Files.createDirectories(directory);
            try (var files = Files.list(directory)) {
                return files.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .filter(path -> path.getFileName().toString().endsWith(EXTENSION)).sorted().toList();
            }
        } catch (IOException ignored) {
            return List.of();
        }
    }
}
