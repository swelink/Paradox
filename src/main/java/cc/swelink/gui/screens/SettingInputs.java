package cc.swelink.gui.screens;

import static cc.swelink.gui.screens.ClickGuiDraw.inside;
import static cc.swelink.gui.screens.ClickGuiDraw.label;

import cc.swelink.renderer.Renderer2D;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.Setting;
import cc.swelink.settings.StringSetting;
import cc.swelink.systems.modules.Module;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.IntSupplier;

final class SettingInputs {
    private static final float SETTING_FONT = ClickGuiStyle.SETTING_FONT_SIZE;
    private static final float EDGE = ClickGuiStyle.EDGE;

    private final Font font;
    private final GuiAnimations animations;
    private final IntSupplier accent;
    private final EditBox sliderInput;
    private final Map<StringSetting, TextField> textFields = new IdentityHashMap<>();
    private IntSetting editingSlider;
    private StringSetting editingText;
    private float sliderClickX = Float.NaN;
    private float sliderInputLeft;
    private float sliderInputRight;
    private float sliderInputCenterY;
    private long sliderEditedAt;

    SettingInputs(Font font, GuiAnimations animations, IntSupplier accent) {
        this.font = font;
        this.animations = animations;
        this.accent = accent;
        sliderInput = new EditBox(font, Component.literal("Slider value"));
        sliderInput.setMaxLength(12);
    }

    boolean typing() {
        return editingSlider != null || editingText != null;
    }

    boolean editing(Setting<?> setting) {
        return setting == editingSlider;
    }

    float sliderTextWidth(Renderer2D renderer) {
        return renderer.text.measure(sliderInput.getValue() + editingSlider.typedSuffix(), SETTING_FONT).width();
    }

    void drawText(Renderer2D renderer, StringSetting setting, float x, float y, float deltaTime) {
        var field = textField(setting);
        boolean focused = setting == editingText;
        if (!focused && !field.box().getValue().equals(setting.get())) field.box().setValue(setting.get());
        field.input().draw(renderer, field.box(), setting.name(), focused, x + EDGE, y + 4, ClickGuiStyle.PANEL_WIDTH - EDGE * 2,
                ClickGuiStyle.SETTING_ROW_HEIGHT - 8, accent.getAsInt(), deltaTime);
    }

    void startText(StringSetting setting) {
        editingText = setting;
        var field = textField(setting);
        field.box().setFocused(true);
        field.box().moveCursorToEnd(false);
        field.input().edited();
    }

    void forget(Module module) {
        for (Setting<?> setting : module.settings()) {
            if (setting instanceof StringSetting text) textFields.remove(text);
        }
    }

    void stopText() {
        if (editingText == null) return;
        textField(editingText).box().setFocused(false);
        editingText = null;
    }

    void drawSlider(Renderer2D renderer, float right, float centerY) {
        String typed = sliderInput.getValue();
        String suffix = editingSlider.typedSuffix();
        float numberRight = right - renderer.text.measure(suffix, SETTING_FONT).width();
        float left = numberRight - renderer.text.measure(typed, SETTING_FONT).width();
        sliderInputLeft = left;
        sliderInputRight = right;
        sliderInputCenterY = centerY;
        if (!Float.isNaN(sliderClickX)) placeCursor(renderer, typed, left);
        int cursor = sliderInput.getCursorPosition();
        float caret = left + renderer.text.measure(typed.substring(0, cursor), SETTING_FONT).width();
        String selected = sliderInput.getHighlighted();
        if (!selected.isEmpty()) {
            int end = cursor + selected.length();
            if (end > typed.length() || !typed.substring(cursor, end).equals(selected)) end = cursor - selected.length();
            float other = left + renderer.text.measure(typed.substring(0, end), SETTING_FONT).width();
            renderer.sdf.roundedRect(Math.min(caret, other), centerY - 8, Math.abs(other - caret), 16, 4,
                    ARGB.color(0x50, accent.getAsInt()));
        }
        label(renderer, typed, left, centerY, SETTING_FONT, ClickGuiStyle.MODULE_TEXT);
        label(renderer, suffix, numberRight, centerY, SETTING_FONT, ClickGuiStyle.MODULE_TEXT);
        float idle = (System.nanoTime() - sliderEditedAt) * 1e-9f;
        if (idle < 0.5f || idle % 1 < 0.5f) {
            renderer.sdf.roundedRect(caret, centerY - 7, 1, 14, 0.5f, accent.getAsInt());
        }
    }

    boolean clickSlider(float x, float y) {
        if (editingSlider == null
                || !inside(x, y, sliderInputLeft - 4, sliderInputCenterY - 10, sliderInputRight - sliderInputLeft + 8, 20)) {
            return false;
        }
        sliderClickX = x;
        sliderEditedAt = System.nanoTime();
        return true;
    }

    void startSlider(IntSetting slider, float clickX) {
        editingSlider = slider;
        sliderInput.setFocused(true);
        sliderInput.setValue(slider.typedValue());
        sliderClickX = clickX;
        sliderEditedAt = System.nanoTime();
    }

    void stopSlider(boolean apply) {
        if (editingSlider == null) return;
        if (apply) {
            try {
                editingSlider.setTyped(Double.parseDouble(sliderInput.getValue()));
                animations.setting(editingSlider).pulse = 1;
                animations.setting(editingSlider).pulseMotion.reset(1);
            } catch (NumberFormatException ignored) {
            }
        }
        editingSlider = null;
        sliderInput.setFocused(false);
    }

    boolean keyPressed(KeyEvent event) {
        if (editingText != null) {
            if (event.key() == InputConstants.KEY_ESCAPE || event.key() == InputConstants.KEY_RETURN
                    || event.key() == InputConstants.KEY_NUMPADENTER) {
                stopText();
            } else {
                var field = textField(editingText);
                field.box().keyPressed(event);
                field.input().edited();
            }
            return true;
        }
        if (editingSlider == null) return false;
        if (event.key() == InputConstants.KEY_ESCAPE) {
            stopSlider(false);
        } else if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            stopSlider(true);
        } else {
            sliderInput.keyPressed(event);
            sliderEditedAt = System.nanoTime();
        }
        return true;
    }

    boolean charTyped(CharacterEvent event) {
        if (editingText != null) return textField(editingText).box().charTyped(event);
        int typed = event.codepoint();
        if (!Character.isDigit(typed) && typed != '.' && typed != '-' && typed != '+') return true;
        sliderEditedAt = System.nanoTime();
        return sliderInput.charTyped(event);
    }

    private void placeCursor(Renderer2D renderer, String typed, float left) {
        int closest = 0;
        float nearest = Float.MAX_VALUE;
        for (int index = 0; index <= typed.length(); index++) {
            float stop = left + renderer.text.measure(typed.substring(0, index), SETTING_FONT).width();
            if (Math.abs(stop - sliderClickX) < nearest) {
                nearest = Math.abs(stop - sliderClickX);
                closest = index;
            }
        }
        sliderInput.setCursorPosition(closest);
        sliderInput.setHighlightPos(closest);
        sliderClickX = Float.NaN;
    }

    private TextField textField(StringSetting setting) {
        return textFields.computeIfAbsent(setting, ignored -> {
            var field = new TextField(new EditBox(font, Component.literal(setting.name())), new AnimatedInput());
            field.box().setMaxLength(setting.maxLength());
            field.box().setValue(setting.get());
            field.input().changed(setting.get());
            field.box().setResponder(value -> {
                field.input().changed(value);
                setting.setValue(value);
            });
            return field;
        });
    }

    private record TextField(EditBox box, AnimatedInput input) {
    }
}
