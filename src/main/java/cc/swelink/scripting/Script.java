package cc.swelink.scripting;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.Module;

import java.nio.file.Path;

public final class Script {
    public static final String CONFIG_PREFIX = "Script:";

    private final Path file;
    private final String name;
    private Module module;

    Script(Path file) {
        this.file = file;
        String fileName = file.getFileName().toString();
        name = fileName.substring(0, fileName.lastIndexOf('.'));
    }

    public static boolean owns(Object value) {
        return value != null && value.getClass().getClassLoader() instanceof ScriptClassLoader;
    }

    public static boolean handled(Object owner) {
        if (owner == null || !(owner.getClass().getClassLoader() instanceof ScriptClassLoader loader)) return false;
        loader.script().failed();
        return true;
    }

    public String name() {
        return name;
    }

    void load(ScriptCompiler compiler) {
        try {
            var loader = new ScriptClassLoader(this, compiler.compile(file));
            Class<?> type = loader.loadClass(name);
            if (!Module.class.isAssignableFrom(type)) return;
            var created = (Module) type.getConstructor().newInstance();
            if (!Paradox.MODULES.register(created)) return;
            module = created;
            Paradox.CONFIGS.restore(created);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            failed();
        }
    }

    void unload() {
        if (module == null) return;
        Paradox.CONFIGS.remember(module);
        module.setEnabled(false);
        Paradox.MODULES.unregister(module);
        module = null;
    }

    void failed() {
        if (module != null) module.setEnabled(false);
    }
}
