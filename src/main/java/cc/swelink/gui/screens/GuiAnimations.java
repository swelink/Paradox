package cc.swelink.gui.screens;

import cc.swelink.settings.Setting;
import cc.swelink.systems.modules.Module;

import java.util.IdentityHashMap;
import java.util.Map;

final class GuiAnimations {
    private final Map<Module, ModuleAnimation> modules = new IdentityHashMap<>();
    private final Map<Setting<?>, SettingAnimation> settings = new IdentityHashMap<>();

    ModuleAnimation module(Module module) {
        return modules.computeIfAbsent(module, key -> new ModuleAnimation(module.isEnabled()));
    }

    SettingAnimation setting(Setting<?> setting) {
        return settings.computeIfAbsent(setting, SettingAnimation::new);
    }

    void replace(Module from, Module to) {
        ModuleAnimation module = modules.remove(from);
        if (module != null && to != null) modules.put(to, module);
        for (Setting<?> old : from.settings()) {
            SettingAnimation state = settings.remove(old);
            Setting<?> match = to == null ? null : counterpart(to, old);
            if (state != null && match != null) settings.put(match, state);
        }
    }

    static Setting<?> counterpart(Module module, Setting<?> setting) {
        for (Setting<?> other : module.settings()) {
            if (other.getClass() == setting.getClass() && other.name().equals(setting.name())) return other;
        }
        return null;
    }
}
