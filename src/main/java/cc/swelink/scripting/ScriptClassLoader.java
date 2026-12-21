package cc.swelink.scripting;

import java.util.Map;

final class ScriptClassLoader extends ClassLoader {
    private final Script script;
    private final Map<String, byte[]> classes;

    ScriptClassLoader(Script script, Map<String, byte[]> classes) {
        super("Script " + script.name(), ScriptClassLoader.class.getClassLoader());
        this.script = script;
        this.classes = classes;
    }

    Script script() {
        return script;
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        byte[] bytes = classes.get(name);
        if (bytes == null) throw new ClassNotFoundException(name);
        return defineClass(name, bytes, 0, bytes.length);
    }
}
