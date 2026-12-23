package cc.swelink.gui.screens;

import cc.swelink.renderer.TextRenderer;
import cc.swelink.settings.ChoiceSetting;
import cc.swelink.settings.ColorSetting;
import cc.swelink.settings.Setting;
import cc.swelink.systems.hud.HudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.ModuleManager;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class ClickGuiRows {
    private static final float ROW_HEIGHT = ClickGuiStyle.ROW_HEIGHT;
    private static final float MODE_LABEL = ClickGuiStyle.MODE_LABEL;
    private static final float SETTING_ROW_HEIGHT = ClickGuiStyle.SETTING_ROW_HEIGHT;
    private static final float SETTINGS_SPACING = ClickGuiStyle.SETTINGS_SPACING;

    private final ModuleManager manager;
    private final GuiAnimations animations;
    private final TextRenderer measureText;

    ClickGuiRows(ModuleManager manager, GuiAnimations animations, TextRenderer measureText) {
        this.manager = manager;
        this.animations = animations;
        this.measureText = measureText;
    }

    record Block(int start, int end, float y, float height) {
    }

    record Placed(Row row, float y) {
    }

    static List<Block> blocks(List<Row> rows) {
        List<Block> blocks = new ArrayList<>();
        float y = 0;
        int index = 0;
        while (index < rows.size()) {
            Module module = rows.get(index).module();
            int end = index;
            float height = 0;
            while (end < rows.size() && rows.get(end).module() == module) {
                height += rows.get(end).height();
                end++;
            }
            blocks.add(new Block(index, end, y, height));
            y += height;
            index = end;
        }
        return blocks;
    }

    static List<Placed> placed(Panel panel, List<Row> rows) {
        List<Placed> placed = new ArrayList<>();
        float y = panel.y - panel.scroll;
        for (Row row : rows) {
            placed.add(new Placed(row, y));
            y += row.height();
        }
        return placed;
    }

    boolean chips(Setting<?> setting) {
        return Chips.fits(measureText, setting);
    }

    List<Row> rows(Panel panel) {
        List<Row> rows = new ArrayList<>();
        for (Module module : manager.modules()) {
            if (!belongs(panel, module)) continue;
            float shown = animations.module(module).shown;
            if (shown <= 0.001f) continue;
            if (shown >= 0.999f) rows.addAll(moduleRows(module));
            else revealModule(moduleRows(module), shown, rows);
        }
        return rows;
    }

    float contentHeight(Panel panel, List<Row> rows) {
        float height = 0;
        for (Row row : rows) height += row.height();
        return height;
    }

    private static boolean belongs(Panel panel, Module module) {
        if (panel.category == Category.CONFIG) return false;
        if (module.category() == Category.SCRIPTS) return panel.category == Category.SCRIPTS;
        if (panel.category == Category.HUD) return module instanceof HudElement;
        return !(module instanceof HudElement) && module.category() == panel.category;
    }

    private List<Row> moduleRows(Module module) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.module(module, ROW_HEIGHT));
        float amount = animations.module(module).open;
        if (amount <= 0) return rows;
        List<Row> settingsRows = settingsRows(module);
        float settingsHeight = 0;
        for (Row row : settingsRows) settingsHeight += row.height();
        float padding = SETTINGS_SPACING * 2;
        float visibleHeight = (settingsHeight + padding) * amount;
        float spacingAmount = Math.min(1, visibleHeight / padding);
        rows.add(Row.spacing(module, spacingAmount));
        float remaining = Math.max(0, visibleHeight - padding);
        for (Row row : settingsRows) {
            float rowHeight = row.height();
            float reveal = Math.clamp(remaining / rowHeight, 0, 1);
            if (reveal > 0) {
                float groupHeight = Math.min(row.groupHeight(), remaining + row.groupOffset());
                rows.add(row.copy(row.amount() * reveal, row.groupOffset(), groupHeight));
            }
            remaining -= rowHeight;
        }
        rows.add(Row.spacing(module, spacingAmount + Math.max(0, remaining) / SETTINGS_SPACING));
        return rows;
    }

    private static void revealModule(List<Row> block, float visibility, List<Row> rows) {
        float total = 0;
        for (Row row : block) total += row.height();
        float remaining = total * visibility;
        for (Row row : block) {
            float height = row.height();
            float reveal = height > 0 ? Math.clamp(remaining / height, 0, 1) : remaining > 0 ? 1 : 0;
            if (reveal > 0) {
                if (row.spacer()) {
                    rows.add(Row.spacing(row.module(), row.amount() * reveal));
                } else if (row.setting() == null) {
                    rows.add(Row.module(row.module(), ROW_HEIGHT, reveal));
                } else {
                    float groupHeight = Math.min(row.groupHeight(), remaining + row.groupOffset());
                    rows.add(row.copy(row.amount() * reveal, row.groupOffset(), groupHeight));
                }
            }
            remaining -= height;
        }
    }

    private Map<Setting<?>, Float> revealedVisibility(Module module) {
        Map<Setting<?>, Float> result = new IdentityHashMap<>();
        List<Setting<?>> run = new ArrayList<>();
        for (Setting<?> setting : module.settings()) {
            float visibility = animations.setting(setting).visibility;
            if (visibility > 0 && visibility < 0.999f) {
                run.add(setting);
                continue;
            }
            revealRun(run, result);
            if (visibility > 0) result.put(setting, visibility);
        }
        revealRun(run, result);
        return result;
    }

    private void revealRun(List<Setting<?>> run, Map<Setting<?>, Float> result) {
        if (run.isEmpty()) return;
        revealRun(run, result, true);
        revealRun(run, result, false);
        run.clear();
    }

    private void revealRun(List<Setting<?>> run, Map<Setting<?>, Float> result, boolean appearing) {
        float visibility = 0;
        float total = 0;
        for (Setting<?> setting : run) {
            if (setting.isVisible() != appearing) continue;
            visibility = Math.max(visibility, animations.setting(setting).visibility);
            total += fullSettingHeight(setting);
        }
        float remaining = total * visibility;
        for (Setting<?> setting : run) {
            if (setting.isVisible() != appearing) continue;
            float height = fullSettingHeight(setting);
            float reveal = Math.clamp(remaining / height, 0, 1);
            if (reveal > 0) result.put(setting, reveal);
            remaining -= height;
        }
    }

    private float fullSettingHeight(Setting<?> setting) {
        if (setting instanceof ColorSetting color) {
            return SETTING_ROW_HEIGHT + ClickGuiStyle.PICKER_HEIGHT * animations.setting(color).dropdown;
        }
        if (setting instanceof ChoiceSetting mode && !chips(setting)) {
            return MODE_LABEL + SETTING_ROW_HEIGHT + mode.choices().size() * SETTING_ROW_HEIGHT * animations.setting(setting).dropdown;
        }
        if (chips(setting)) return Chips.ROW_HEIGHT;
        return Row.settingHeight(setting);
    }

    private List<Row> settingsRows(Module module) {
        List<Row> rows = new ArrayList<>();
        List<Row> group = new ArrayList<>();
        Map<Setting<?>, Float> revealed = revealedVisibility(module);
        float separator = 0;
        for (Setting<?> setting : module.settings()) {
            Float shown = revealed.get(setting);
            if (shown == null) continue;
            float visibility = shown;
            if (setting instanceof ColorSetting color) {
                separator = appendSettingsGroup(rows, group, module, separator);
                group.clear();
                group.add(new Row(module, setting, visibility));
                float reveal = animations.setting(color).dropdown * visibility;
                if (reveal > 0) group.add(new Row(module, setting, reveal, 0, 0, false, null, true));
                separator = appendSettingsGroup(rows, group, module, separator);
                group.clear();
            } else if (chips(setting)) {
                group.add(new Row(module, setting, visibility).sized(Chips.ROW_HEIGHT));
            } else if (setting instanceof ChoiceSetting mode) {
                separator = appendSettingsGroup(rows, group, module, separator);
                group.clear();
                group.add(new Row(module, setting, visibility).sized(MODE_LABEL + SETTING_ROW_HEIGHT));
                float remaining = mode.choices().size() * SETTING_ROW_HEIGHT * animations.setting(setting).dropdown * visibility;
                for (String choice : mode.choices()) {
                    float reveal = Math.clamp(remaining / SETTING_ROW_HEIGHT, 0, 1);
                    if (reveal > 0) group.add(new Row(module, setting, reveal, 0, 0, false, choice, false));
                    remaining -= SETTING_ROW_HEIGHT;
                }
                separator = appendSettingsGroup(rows, group, module, separator);
                group.clear();
            } else {
                group.add(new Row(module, setting, visibility));
            }
        }
        appendSettingsGroup(rows, group, module, separator);
        return rows;
    }

    private float appendSettingsGroup(List<Row> rows, List<Row> group, Module module, float separator) {
        if (group.isEmpty()) return separator;
        float height = 0;
        float visibility = 0;
        for (Row row : group) {
            height += row.height();
            visibility = Math.max(visibility, row.amount());
        }
        boolean boxed = boxed(group.getFirst().setting());
        if (!rows.isEmpty()) {
            float previous = 0;
            for (Row row : rows) {
                if (!row.spacer()) previous = Math.max(previous, row.amount());
            }
            if (!boxed) previous = Math.min(previous, separator);
            float spacing = SETTINGS_SPACING * Math.min(visibility, previous);
            float gap = Math.min(SETTINGS_SPACING * previous, height + spacing);
            float trim = gap - spacing;
            for (int i = group.size() - 1; i >= 0 && trim > 0; i--) {
                Row row = group.get(i);
                float rowHeight = row.height();
                if (rowHeight <= 0) continue;
                float cut = Math.min(trim, rowHeight);
                group.set(i, row.copy(row.amount() * (rowHeight - cut) / rowHeight, 0, 0));
                trim -= cut;
                height -= cut;
            }
            rows.add(Row.spacing(module, gap / SETTINGS_SPACING));
        }
        float offset = 0;
        for (Row row : group) {
            rows.add(row.copy(row.amount(), offset, height));
            offset += row.height();
        }
        return boxed ? Math.max(separator, visibility) : separator * (1 - visibility);
    }

    private boolean boxed(Setting<?> setting) {
        return setting instanceof ColorSetting || setting instanceof ChoiceSetting && !chips(setting);
    }
}
