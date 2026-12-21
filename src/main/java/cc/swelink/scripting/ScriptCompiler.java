package cc.swelink.scripting;

import net.fabricmc.loader.api.FabricLoader;

import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class ScriptCompiler implements AutoCloseable {
    private static final List<String> OPTIONS = List.of("-proc:none", "-g", "-nowarn", "-Xlint:none");
    private final JavaCompiler compiler;
    private final StandardJavaFileManager files;

    ScriptCompiler() {
        compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("Scripts need a Java runtime that includes the compiler");
        files = compiler.getStandardFileManager(null, Locale.ROOT, StandardCharsets.UTF_8);
        try {
            files.setLocationFromPaths(StandardLocation.CLASS_PATH, classPath());
            files.setLocationFromPaths(StandardLocation.ANNOTATION_PROCESSOR_PATH, List.of());
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    Map<String, byte[]> compile(Path source) {
        var output = new Output(files);
        var task = compiler.getTask(Writer.nullWriter(), output, diagnostic -> {
        }, OPTIONS, null, files.getJavaFileObjects(source));
        if (!task.call()) throw new IllegalArgumentException(source.getFileName() + " does not compile");
        return output.classes;
    }

    @Override
    public void close() {
        try {
            files.close();
        } catch (IOException ignored) {
        }
    }

    private static List<Path> classPath() {
        var paths = new LinkedHashSet<Path>();
        for (String entry : System.getProperty("java.class.path", "").split(File.pathSeparator)) {
            if (!entry.isEmpty()) paths.add(Path.of(entry));
        }
        for (var mod : FabricLoader.getInstance().getAllMods()) paths.addAll(mod.getRootPaths());
        return paths.stream().filter(ScriptCompiler::readable).toList();
    }

    private static boolean readable(Path path) {
        String scheme = path.getFileSystem().provider().getScheme();
        return (scheme.equals("file") || scheme.equals("jar")) && Files.exists(path);
    }

    private static final class Output extends ForwardingJavaFileManager<StandardJavaFileManager> {
        private final Map<String, byte[]> classes = new HashMap<>();

        private Output(StandardJavaFileManager files) {
            super(files);
        }

        @Override
        public JavaFileObject getJavaFileForOutput(Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
            return new SimpleJavaFileObject(URI.create("bytes:///" + className.replace('.', '/') + kind.extension), kind) {
                @Override
                public OutputStream openOutputStream() {
                    return new ByteArrayOutputStream() {
                        @Override
                        public void close() {
                            classes.put(className, toByteArray());
                        }
                    };
                }
            };
        }

        @Override
        public void close() {
        }
    }
}
