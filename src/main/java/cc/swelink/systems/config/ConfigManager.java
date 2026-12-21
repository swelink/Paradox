package cc.swelink.systems.config;

import cc.swelink.scripting.Script;
import cc.swelink.settings.BindModeSetting;
import cc.swelink.settings.BindSetting;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ColorSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.StringSetting;
import cc.swelink.settings.Setting;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.combat.AutoMaceModule;
import cc.swelink.systems.modules.combat.MaceAuraModule;
import cc.swelink.systems.modules.movement.elytraboost.ElytraBoostModule;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.ModuleManager;
import cc.swelink.systems.modules.client.ClickGuiModule;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String SECOND = ":second";
    private static final String RAINBOW = ":rainbow";
    private static final String COLORS = "color:Colors:1";
    private static final String LEGACY_PRIMARY = "color:Primary:1";
    private static final String LEGACY_SECONDARY = "color:Secondary:1";
    private final ModuleManager manager;
    private final Path directory;
    private final Map<String, JsonObject> scriptData = new LinkedHashMap<>();

    public ConfigManager(ModuleManager manager, Path gameDirectory) {
        this.manager = manager;
        directory = gameDirectory.resolve("Paradox").resolve("configs").toAbsolutePath().normalize();
    }

    public void init() {
        try {
            Files.createDirectories(directory);
        } catch (IOException ignored) {
        }
    }

    public List<String> list() throws IOException {
        Files.createDirectories(directory);
        try (var files = Files.list(directory)) {
            return files.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - 5)).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
    }

    public void save(String name) throws IOException {
        save(file(name));
    }

    public void autosave() {
        try {
            save(autosaveFile());
        } catch (IOException | RuntimeException ignored) {
        }
    }

    public void loadAutosave() {
        if (!Files.isRegularFile(autosaveFile(), LinkOption.NOFOLLOW_LINKS)) return;
        try {
            load(autosaveFile());
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private Path autosaveFile() {
        return directory.getParent().resolve("autosave.json");
    }

    private void save(Path target) throws IOException {
        var root = new JsonObject();
        root.addProperty("version", 1);
        var modules = new JsonObject();
        for (Module module : manager.modules()) modules.add(module.configKey(), data(module));
        for (var entry : scriptData.entrySet()) {
            if (!modules.has(entry.getKey())) modules.add(entry.getKey(), entry.getValue());
        }
        root.add("modules", modules);
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), ".saving-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(root));
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public void load(String name) throws IOException {
        load(file(name));
    }

    private void load(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Config not found");
        if (Files.size(path) > 1_048_576) throw new IOException("Config is too large");
        List<LoadPlan> plans = new ArrayList<>();
        try {
            var root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            if (integer(root.get("version")) != 1) throw new IllegalArgumentException("Unsupported config version");
            var modules = root.getAsJsonObject("modules");
            for (Module module : manager.modules()) {
                String key = module.configKey();
                if (!modules.has(key) && module instanceof ElytraBoostModule && modules.has("ElytraFlyModule")) key = "ElytraFlyModule";
                if (!modules.has(key) && module instanceof MaceAuraModule && modules.has("AutoMaceModule")) key = "AutoMaceModule";
                if (module instanceof AutoMaceModule && !modules.has("MaceAuraModule")) continue;
                if (!modules.has(key)) continue;
                var data = modules.getAsJsonObject(key);
                plans.add(plan(module, data, data.getAsJsonObject("settings")));
            }
            rememberScripts(modules);
        } catch (RuntimeException error) {
            throw new IOException("Invalid config: " + error.getMessage(), error);
        }
        for (var plan : plans) if (!(plan.module() instanceof ClickGuiModule)) plan.module().setEnabled(false);
        for (var plan : plans) for (var change : plan.changes()) change.run();
        for (var plan : plans) if (!(plan.module() instanceof ClickGuiModule)) plan.module().setEnabled(plan.enabled());
    }

    public void remember(Module module) {
        scriptData.put(module.configKey(), data(module));
    }

    public void restore(Module module) {
        var data = scriptData.get(module.configKey());
        if (data == null) return;
        try {
            var plan = plan(module, data, data.getAsJsonObject("settings"));
            for (var change : plan.changes()) change.run();
            module.setEnabled(plan.enabled());
        } catch (RuntimeException ignored) {
        }
    }

    private void rememberScripts(JsonObject modules) {
        scriptData.clear();
        for (var entry : modules.entrySet()) {
            if (entry.getKey().startsWith(Script.CONFIG_PREFIX) && entry.getValue().isJsonObject()) {
                scriptData.put(entry.getKey(), entry.getValue().getAsJsonObject());
            }
        }
    }

    private static JsonObject data(Module module) {
        var data = new JsonObject();
        data.addProperty("enabled", module.isEnabled());
        var settings = new JsonObject();
        for (var entry : settings(module).entrySet()) {
            settings.add(entry.getKey(), value(entry.getValue()));
            if (entry.getValue() instanceof ColorSetting color) {
                settings.addProperty(entry.getKey() + SECOND, color.second());
                settings.addProperty(entry.getKey() + RAINBOW, color.rainbowMask());
            }
        }
        data.add("settings", settings);
        if (module instanceof PlacedHudElement hud) data.add("hud", hud.placement().save());
        return data;
    }

    private static LoadPlan plan(Module module, JsonObject data, JsonObject savedSettings) {
        boolean enabled = bool(data.get("enabled"));
        List<Runnable> changes = new ArrayList<>();
        restoreSettings(module, savedSettings, changes);
        if (module instanceof PlacedHudElement hud && data.has("hud")) {
            var placement = data.getAsJsonObject("hud");
            float horizontal = number(placement.get("horizontal"), 0, 1);
            float vertical = number(placement.get("vertical"), -1, 1);
            float size = number(placement.get("size"), 0.5f, 2.5f);
            boolean centered = bool(placement.get("centered"));
            changes.add(() -> hud.placement().restore(horizontal, vertical, size, centered));
        }
        return new LoadPlan(module, enabled, changes);
    }

    public void copySettings(Module from, Module to) {
        var target = settings(to);
        for (var entry : settings(from).entrySet()) {
            var setting = target.get(entry.getKey());
            if (setting == null) continue;
            try {
                change(setting, value(entry.getValue())).run();
                if (setting instanceof ColorSetting color && entry.getValue() instanceof ColorSetting source) {
                    color.restoreSecond(source.second());
                    color.restoreRainbow(source.rainbowMask());
                }
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static void restoreSettings(Module module, JsonObject saved, List<Runnable> changes) {
        for (var entry : settings(module).entrySet()) {
            String key = entry.getKey();
            if (entry.getValue() instanceof ColorSetting color) {
                restoreColor(color, key, saved, changes);
            } else if (saved.has(key)) {
                changes.add(change(entry.getValue(), saved.get(key)));
            }
        }
    }

    private static void restoreColor(ColorSetting color, String key, JsonObject saved, List<Runnable> changes) {
        boolean legacy = key.equals(COLORS) && !saved.has(key);
        var first = saved.get(legacy ? LEGACY_PRIMARY : key);
        var second = saved.get(legacy ? LEGACY_SECONDARY : key + SECOND);
        if (first != null) {
            int value = integer(first);
            changes.add(() -> color.restoreFirst(value));
        }
        if (second != null) {
            int value = integer(second);
            changes.add(() -> color.restoreSecond(value));
        }
        if (saved.has(key + RAINBOW)) {
            int mask = integer(saved.get(key + RAINBOW));
            changes.add(() -> color.restoreRainbow(mask));
        }
    }

    private static JsonPrimitive value(Setting<?> setting) {
        Object value = setting.get();
        return value instanceof Boolean flag ? new JsonPrimitive(flag)
                : value instanceof Number number ? new JsonPrimitive(number) : new JsonPrimitive(value.toString());
    }

    public void delete(String name) throws IOException {
        if (!Files.deleteIfExists(file(name))) throw new IOException("Config not found");
    }

    private Path file(String input) {
        String name = input.strip();
        if (name.endsWith(".json")) name = name.substring(0, name.length() - 5);
        if (!name.matches("[A-Za-z0-9][A-Za-z0-9 _.-]{0,63}") || name.endsWith(".")) {
            throw new IllegalArgumentException("Use 1–64 letters, numbers, spaces, dots, dashes or underscores");
        }
        return directory.resolve(name + ".json");
    }

    private static Map<String, Setting<?>> settings(Module module) {
        Map<String, Setting<?>> result = new LinkedHashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (var setting : module.settings()) {
            String type = setting instanceof BindModeSetting ? "bind-mode" : setting instanceof BindSetting ? "bind"
                    : setting instanceof ColorSetting ? "color" : setting instanceof IntSetting ? "number"
                    : setting instanceof BooleanSetting ? "boolean" : setting instanceof ModeSetting ? "mode"
                    : setting instanceof StringSetting ? "text" : null;
            if (type == null) continue;
            String key = type + ":" + setting.name();
            int occurrence = counts.merge(key, 1, Integer::sum);
            result.put(key + ":" + occurrence, setting);
        }
        return result;
    }

    private static Runnable change(Setting<?> setting, JsonElement value) {
        if (setting instanceof BooleanSetting flag) {
            boolean enabled = bool(value);
            return () -> flag.setValue(enabled);
        }
        if (setting instanceof BindModeSetting bindMode) {
            var mode = BindModeSetting.Mode.valueOf(value.getAsString());
            return () -> bindMode.select(mode);
        }
        if (setting instanceof StringSetting text) {
            String typed = value.getAsString();
            return () -> text.setValue(typed);
        }
        if (setting instanceof ModeSetting mode) {
            String choice = value.getAsString();
            if (!mode.choices().contains(choice)) return () -> { };
            return () -> mode.selectChoice(choice);
        }
        int number = integer(value);
        if (setting instanceof ColorSetting color) return () -> color.restoreFirst(number);
        if (setting instanceof IntSetting slider) return () -> slider.restore(number);
        if (setting instanceof BindSetting bind) {
            if (number < -33) throw new IllegalArgumentException("Invalid keybind");
            return () -> bind.bind(number);
        }
        throw new IllegalArgumentException("Unsupported setting");
    }

    private static int integer(JsonElement value) {
        return value.getAsBigDecimal().intValueExact();
    }

    private static boolean bool(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("Expected a boolean");
        }
        return value.getAsBoolean();
    }

    private static float number(JsonElement value, float minimum, float maximum) {
        float number = value.getAsFloat();
        if (!Float.isFinite(number) || number < minimum || number > maximum) {
            throw new IllegalArgumentException("Invalid placement value");
        }
        return number;
    }

    private record LoadPlan(Module module, boolean enabled, List<Runnable> changes) {
    }
}
