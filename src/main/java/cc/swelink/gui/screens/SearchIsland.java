package cc.swelink.gui.screens;

import static cc.swelink.gui.screens.ClickGuiDraw.inside;
import static cc.swelink.gui.screens.ClickGuiDraw.mix;

import cc.swelink.Paradox;
import cc.swelink.renderer.Glass;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SpringAnimation;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.UiTokens;
import cc.swelink.systems.modules.Module;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;

final class SearchIsland {
    private static final float SCALE = 40f / 30f;
    private static final float HEIGHT = 30 * SCALE;
    private static final float RADIUS = HEIGHT / 2;
    private static final float FONT_SIZE = UiTokens.TEXT_TITLE * SCALE;
    private static final float ICON_SIZE = 15 * SCALE;
    private static final float ICON_INSET = (HEIGHT - ICON_SIZE) / 2;
    private static final float ICON_GAP = 6 * SCALE;
    private static final float TEXT_LEFT = ICON_INSET + ICON_SIZE + ICON_GAP;
    private static final float PADDING = UiTokens.SPACE_M * SCALE;
    private static final float ACTIVE_WIDTH = 300;
    private static final float BOTTOM_MARGIN = 16;
    private static final Identifier ICON = Paradox.id("icons/clickgui/search.png");
    private static final String PLACEHOLDER = "Search";

    private final EditBox box;
    private final AnimatedInput input = new AnimatedInput(FONT_SIZE);
    private final SpringAnimation width = new SpringAnimation();
    private final SpringAnimation focus = new SpringAnimation();
    private boolean focused;
    private String query = "";
    private float x;
    private float y;
    private float currentWidth;

    SearchIsland(Font font) {
        box = new EditBox(font, Component.literal(PLACEHOLDER));
        box.setMaxLength(32);
        box.setResponder(value -> {
            input.changed(value);
            query = value.replace(" ", "").toLowerCase(Locale.ROOT);
        });
    }

    boolean matches(Module module) {
        return query.isEmpty() || module.name().toLowerCase(Locale.ROOT).contains(query);
    }

    boolean filtering() {
        return !query.isEmpty();
    }

    boolean focused() {
        return focused;
    }

    void focus() {
        focused = true;
        box.setFocused(true);
        box.moveCursorToEnd(false);
        input.edited();
    }

    void unfocus() {
        focused = false;
        box.setFocused(false);
    }

    void clear() {
        box.setValue("");
    }

    void reset() {
        unfocus();
        clear();
        input.reset();
        width.reset(0);
        focus.reset(0);
    }

    float[] bounds() {
        return new float[] {x, y, currentWidth, HEIGHT};
    }

    boolean contains(float mouseX, float mouseY) {
        return inside(mouseX, mouseY, x, y, currentWidth, HEIGHT);
    }

    boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            if (!box.getValue().isEmpty()) clear();
            else unfocus();
        } else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            unfocus();
        } else {
            box.keyPressed(event);
            input.edited();
        }
        return true;
    }

    boolean charTyped(CharacterEvent event) {
        return box.charTyped(event);
    }

    void draw(Renderer2D renderer, float screenWidth, float screenHeight, float delta) {
        boolean active = focused || filtering();
        float amount = Math.clamp(focus.update(focused ? 1 : 0, 26, delta), 0, 1);
        float idleWidth = TEXT_LEFT + renderer.text.measure(PLACEHOLDER, FONT_SIZE).width() + PADDING;
        float target = active ? Math.max(idleWidth, ACTIVE_WIDTH) : idleWidth;
        if (width.value() <= 0) width.reset(target);
        currentWidth = width.update(target, 32, 1, delta);
        x = (screenWidth - currentWidth) / 2;
        y = screenHeight - BOTTOM_MARGIN - HEIGHT;

        if (ClickGuiStyle.glass()) {
            renderer.blur.frostedGlass(renderer, Glass.HUD, x, y, currentWidth, HEIGHT, RADIUS, ThemeColors.hudPanel());
        }
        renderer.sdf.roundedRect(x, y, currentWidth, HEIGHT, RADIUS, ClickGuiStyle.bodyFill());

        float centerY = y + HEIGHT / 2;
        renderer.textures.icon(ICON, x + ICON_INSET, centerY - ICON_SIZE / 2, ICON_SIZE,
                mix(ClickGuiStyle.muted(), ClickGuiStyle.text(), amount));

        float right = x + currentWidth - PADDING;
        try (var clip = renderer.clips.push(x, y, currentWidth, HEIGHT)) {
            float left = x + TEXT_LEFT;
            input.draw(renderer, box, PLACEHOLDER, focused, left - 1, y + 4, Math.max(0, right - left + 1), HEIGHT - 8,
                    ThemeColors.primary(), delta);
        }
    }

}
