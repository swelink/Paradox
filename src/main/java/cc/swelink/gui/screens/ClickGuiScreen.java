package cc.swelink.gui.screens;

import cc.swelink.Paradox;
import cc.swelink.renderer.UiTokens;
import static cc.swelink.gui.screens.ClickGuiDraw.clip;
import static cc.swelink.gui.screens.ClickGuiDraw.fitLabel;
import static cc.swelink.gui.screens.ClickGuiDraw.inside;
import static cc.swelink.gui.screens.ClickGuiDraw.label;
import static cc.swelink.gui.screens.ClickGuiDraw.mix;
import static cc.swelink.gui.screens.ClickGuiDraw.onScrollbar;
import static cc.swelink.gui.screens.ClickGuiDraw.scrollbar;
import static cc.swelink.gui.screens.ClickGuiDraw.scrollbarGrab;
import static cc.swelink.gui.screens.ClickGuiDraw.scrollbarScroll;

import cc.swelink.renderer.AccentWave;
import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.GuiViewport;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SpringAnimation;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.UiScale;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.UniformGuiFade;
import cc.swelink.settings.ActionSetting;
import cc.swelink.settings.BindSetting;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ChoiceSetting;
import cc.swelink.settings.ColorSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.Setting;
import cc.swelink.settings.SliderSetting;
import cc.swelink.settings.StringSetting;
import cc.swelink.scripting.Script;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.ModuleManager;
import cc.swelink.systems.modules.client.ClickGuiModule;
import cc.swelink.systems.modules.combat.AutoAnchorModule;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.ARGB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;

public class ClickGuiScreen extends Screen {
    private static final Category[] CATEGORIES = {Category.COMBAT, Category.PLAYER, Category.RENDER,
            Category.MOVEMENT, Category.EXPLOIT, Category.CLIENT, Category.SCRIPTS, Category.CONFIG};

    private static final float PANEL_GAP = 17;
    private static final float PANEL_WIDTH = ClickGuiStyle.PANEL_WIDTH;
    private static final float PANEL_RADIUS = ClickGuiStyle.PANEL_RADIUS;
    private static final float ROW_HEIGHT = ClickGuiStyle.ROW_HEIGHT;
    private static final float HEADER_HEIGHT = ROW_HEIGHT;
    private static final float KEY_FONT = UiTokens.TEXT_MICRO;
    private static final float KEY_HEIGHT = 14;
    private static final float KEY_PAD = (KEY_HEIGHT - KEY_FONT * 0.727f) / 2;
    private static final int VISIBLE_MODULES = 18;
    private static final float TITLE_FONT = ClickGuiStyle.MODULE_FONT_SIZE;
    private static final float CATEGORY_ICON = 20;
    private static final float CATEGORY_ICON_GAP = UiTokens.PANEL_ICON_GAP;
    private static final float RELOAD_HIT = 2;
    private static final Identifier PIN_ICON = Paradox.id("icons/clickgui/pin.png");
    private static final Identifier RELOAD_ICON = Paradox.id("icons/clickgui/reload.png");
    private static final float PIN_ICON_SIZE = 14;
    private static final float PIN_GAP = 7;
    private static final int PIN_ON = 0xFFFFFFFF;
    private static final float SCREEN_MARGIN = 8;
    private static final float BASE_SCALE = 0.7f;
    private static final float RESIZE_STEP = 0.1f;
    private static final int BACKGROUND_BLUR_DOWNSAMPLE = 4;
    private static final int BACKGROUND_BLUR_PASSES = 4;
    private static final float CLOSED = 0.03f;
    private static final float WINDOW_FAR = 0.08f;
    private static final float RIPPLE_SECONDS = 0.45f;

    private static final float EDGE = ClickGuiStyle.EDGE;
    private static final float KEY_GAP = 7;
    private static final float ARROW_HALF = 3.5f;
    private static final float ARROW_RISE = 1.9f;
    private static final float ARROW_THICKNESS = 1.4f;
    private static final float HEADER_ARROW_HALF = 6;
    private static final float HEADER_ARROW_RISE = 3.2f;
    private static final float HEADER_ARROW_THICKNESS = 1.8f;

    private static final float MODULE_FONT_SIZE = ClickGuiStyle.MODULE_FONT_SIZE;
    private static final float SETTING_FONT = ClickGuiStyle.SETTING_FONT_SIZE;
    private static final float FONT_SIZE = ClickGuiStyle.FONT_SIZE;
    private static final float SETTING_ROW_HEIGHT = ClickGuiStyle.SETTING_ROW_HEIGHT;

    private static final float MODE_TEXT_PAD = (SETTING_ROW_HEIGHT - SETTING_FONT * 0.727f) / 2;
    private static final float MODE_ARROW_SPACE = 12;
    private static final float MODE_LABEL = ClickGuiStyle.MODE_LABEL;
    private static final float SLIDER_TRACK_Y = 27;
    private static final float SLIDER_TRACK = 4;
    private static final float SLIDER_KNOB = 5;
    private static final float SLIDER_FILL_STRENGTH = 0.6f;

    private static final float DESCRIPTION_FONT = UiTokens.TEXT_CAPTION;
    private static final float DESCRIPTION_PAD = 7;
    private static final float DESCRIPTION_WIDTH = 190;

    private static float resizeScale = 1;
    private static float targetResizeScale = 1;

    private final ModuleManager manager;
    private final Category[] categories;
    private final boolean overlay;
    private final Module owner;
    private final IntSupplier accent;
    private final FrameClock clock = new FrameClock();
    private final List<Panel> panels = new ArrayList<>();
    private final Set<Module> expanded = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Setting<?>> expandedModes = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<ColorSetting> expandedColors = Collections.newSetFromMap(new IdentityHashMap<>());
    private final GuiAnimations animations = new GuiAnimations();
    private final ClickGuiRows layout;
    private final PanelBackground background;
    private final SpringAnimation windowPop = new SpringAnimation();
    private final SpringAnimation descriptionReveal = new SpringAnimation();
    private final SpringAnimation reloadHover = new SpringAnimation();
    private final SpringAnimation reloadSpin = new SpringAnimation();
    private int reloads;

    private ConfigPanel configPanel;
    private SettingInputs inputs;
    private SearchIsland search;
    private Screen returnTo;
    private Screen hosted;
    private Screen cleanViewBackground;
    private float deltaTime;
    private boolean open;
    private boolean closing;
    private boolean detached;
    private Runnable afterClose;
    private boolean describing;
    private Module describedModule;
    private Module shownDescription;
    private BindSetting binding;
    private int capturedBindKey = -1;
    private Panel draggedPanel;
    private Panel scrolledPanel;
    private float scrollGrab;
    private float dragX;
    private float dragY;
    private SliderSetting draggedSlider;
    private float sliderX;
    private ColorSetting draggedColor;
    private Panel colorPanel;
    private boolean draggingHue;

    public ClickGuiScreen(ModuleManager manager, Module owner, IntSupplier accent) {
        this(manager, owner, accent, CATEGORIES, false);
    }

    ClickGuiScreen(ModuleManager manager, Module owner, IntSupplier accent, Category[] categories, boolean overlay) {
        super(Component.literal("Paradox"));
        this.categories = categories;
        this.overlay = overlay;
        this.manager = manager;
        this.owner = owner;
        this.accent = accent;
        layout = new ClickGuiRows(manager, animations, new Renderer2D(null).text);
        background = new PanelBackground(animations, layout);
    }

    @Override
    protected void init() {
        manager.get(AutoAnchorModule.class).cancelForScreen(Minecraft.getInstance());
        if (detached) {
            detached = false;
            closing = false;
        }
        if (configPanel == null) configPanel = new ConfigPanel(minecraft);
        else configPanel.refresh();
        if (inputs == null) inputs = new SettingInputs(minecraft.font, animations, accent);
        if (search == null) search = new SearchIsland(minecraft.font);
        boolean opening = !open;
        if (opening) tickClosedAnimations();
        open = true;
        if (opening) {
            closing = false;
            capturedBindKey = -1;
            windowPop.reset(0);
        }
        if (panels.isEmpty()) layoutPanels();
        for (Panel panel : panels) {
            clampPanel(panel);
            panel.x = panel.targetX;
            panel.y = panel.targetY;
        }
        clock.reset();
        fitBehind(screenBehind(), width, height);
        configPanel.resetClock();
    }

    private float scale() {
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        float pixels = UiScale.of(minecraft) * guiScale * resizeScale * BASE_SCALE;
        return Math.round(pixels * PANEL_WIDTH) / PANEL_WIDTH / guiScale;
    }

    private float screenWidth() {
        return GuiViewport.atScale(minecraft, scale()).width();
    }

    private float screenHeight() {
        return GuiViewport.atScale(minecraft, scale()).height();
    }

    private float maxBodyHeight() {
        return Math.max(ROW_HEIGHT * 2, Math.min(ROW_HEIGHT * VISIBLE_MODULES, screenHeight() - SCREEN_MARGIN * 2 - HEADER_HEIGHT));
    }

    private void layoutPanels() {
        float available = screenWidth() - SCREEN_MARGIN * 2;
        int perRow = Math.max(1, Math.min(categories.length, (int) ((available + PANEL_GAP) / (PANEL_WIDTH + PANEL_GAP))));
        float rowWidth = perRow * PANEL_WIDTH + (perRow - 1) * PANEL_GAP;
        float left = (screenWidth() - rowWidth) / 2;
        float top = Math.max(SCREEN_MARGIN, (screenHeight() - HEADER_HEIGHT - maxBodyHeight()) / 2);
        for (int i = 0; i < categories.length; i++) {
            float x = left + (i % perRow) * (PANEL_WIDTH + PANEL_GAP);
            float y = top + HEADER_HEIGHT + (i / perRow) * (HEADER_HEIGHT + maxBodyHeight() + PANEL_GAP);
            panels.add(new Panel(categories[i], x, y));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        if (!extractBehind(graphics, screenBehind()) && minecraft.level == null) extractPanorama(graphics);
    }

    private Screen screenBehind() {
        return behind(cleanViewBackground);
    }

    static Screen behind(Screen screen) {
        return screen instanceof ClickGuiScreen || screen instanceof HudEditorScreen ? null : screen;
    }

    static void fitBehind(Screen behind, int width, int height) {
        if (behind != null && (behind.width != width || behind.height != height)) behind.resize(width, height);
    }

    static boolean extractBehind(GuiGraphicsExtractor graphics, Screen behind) {
        if (behind == null) return false;
        graphics.extractWithoutMouse(() -> {
            behind.extractBackground(graphics);
            graphics.nextStratum();
            behind.extractRenderState(graphics);
        });
        return true;
    }

    private ModeSetting animation() {
        return Paradox.MODULES.get(ClickGuiModule.class).animation();
    }

    private float windowZoom() {
        if (!HudPopAnimation.zoom(animation())) return 1;
        return HudPopAnimation.scale(Math.clamp(windowPop.value(), 0, 1), WINDOW_FAR);
    }

    private Runnable windowBlur(Renderer2D renderer) {
        if (HudPopAnimation.zoom(animation())) return () -> {
        };
        return HudPopAnimation.blurGroup(renderer, windowPop.value());
    }

    private float windowOpacity() {
        return FrameClock.smoothStep(Math.clamp(windowPop.value(), 0, 1));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        deltaTime = clock.nextDelta();
        float oldWidth = screenWidth();
        float oldHeight = screenHeight();
        resizeScale = FrameClock.approach(resizeScale, targetResizeScale, 18, deltaTime);
        if (Math.abs(resizeScale - targetResizeScale) < 0.0005f) resizeScale = targetResizeScale;
        float shiftX = (screenWidth() - oldWidth) / 2;
        float shiftY = (screenHeight() - oldHeight) / 2;
        if (shiftX != 0 || shiftY != 0) {
            for (Panel panel : panels) {
                panel.targetX += shiftX;
                panel.targetY += shiftY;
                clampPanel(panel);
                panel.x = panel.targetX;
                panel.y = panel.targetY;
            }
        }
        updateAnimations();
        windowPop.update(closing ? 0 : 1, HudPopAnimation.speed(animation()), 0.85f, deltaTime);

        float x = guiMouseX(mouseX);
        float y = guiMouseY(mouseY);
        if (draggedPanel != null) {
            var window = minecraft.getWindow();
            dragPanel(guiMouseX(minecraft.mouseHandler.getScaledXPos(window)), guiMouseY(minecraft.mouseHandler.getScaledYPos(window)));
        }

        Panel hoveredPanel = searchVisible() && search.contains(x, y) ? null : panelAt(x, y);
        if (!overlay) {
            graphics.nextStratum();
            try (var renderer = new Renderer2D(graphics)) {
                renderer.blur.backdrop(renderer, 0, 0, graphics.guiWidth(), graphics.guiHeight(), BACKGROUND_BLUR_DOWNSAMPLE,
                        BACKGROUND_BLUR_PASSES, ARGB.color(Math.round(255 * windowOpacity()), 0xFFFFFF));
            }
        }
        graphics.nextStratum();
        UniformGuiFade.begin(graphics, windowOpacity());

        graphics.nextStratum();
        graphics.pose().pushMatrix();
        graphics.pose().scale(scale());
        try (Renderer2D renderer = new Renderer2D(graphics, TextRenderer.Font.REGULAR)) {
            float centerX = screenWidth() / 2;
            float centerY = screenHeight() / 2;
            graphics.pose().translate(centerX, centerY);
            graphics.pose().scale(windowZoom());
            graphics.pose().translate(-centerX, -centerY);
            List<float[]> drawn = new ArrayList<>();
            for (Panel panel : panels) {
                float[] bounds = {panel.x, panel.y - HEADER_HEIGHT, PANEL_WIDTH,
                        HEADER_HEIGHT + visibleBodyHeight(panel, layout.rows(panel))};
                if (overlapsAny(bounds, drawn)) BlurRenderer.endGroup(renderer);
                drawn.add(bounds);
                boolean top = panel == hoveredPanel;
                Runnable blurred = windowBlur(renderer);
                drawPanel(renderer, panel, top ? x : -1, top ? y : -1);
                blurred.run();
            }
            if (searchVisible()) {
                if (overlapsAny(search.bounds(), drawn)) BlurRenderer.endGroup(renderer);
                Runnable blurred = windowBlur(renderer);
                search.draw(renderer, screenWidth(), screenHeight(), deltaTime);
                blurred.run();
            }
            drawDescription(renderer, x, y);
        } finally {
            graphics.pose().popMatrix();
        }
        UniformGuiFade.end(graphics);
    }

    private static boolean overlapsAny(float[] bounds, List<float[]> others) {
        for (float[] other : others) {
            if (bounds[0] < other[0] + other[2] && other[0] < bounds[0] + bounds[2]
                    && bounds[1] < other[1] + other[3] && other[1] < bounds[1] + bounds[3]) return true;
        }
        return false;
    }

    private boolean searchVisible() {
        return !overlay && search != null;
    }

    private float guiMouseX(double x) {
        float center = screenWidth() / 2;
        return center + ((float) x / scale() - center) / windowZoom();
    }

    private float guiMouseY(double y) {
        float center = screenHeight() / 2;
        return center + ((float) y / scale() - center) / windowZoom();
    }

    private int accentColor() {
        return ARGB.opaque(ThemeColors.primary());
    }

    private int textColor() {
        return ClickGuiStyle.MODULE_TEXT;
    }

    public void openHudEditor() {
        closeThen(() -> {
            minecraft.gui.setScreen(new HudEditorScreen(manager, accent, takeReturn(), true));
        });
    }

    void closeThen(Runnable action) {
        if (!open) {
            action.run();
            return;
        }
        afterClose = action;
        onClose();
    }

    boolean closing() {
        return closing;
    }

    private void drawDescription(Renderer2D renderer, float mouseX, float mouseY) {
        Module module = describing ? describedModule : null;
        describedModule = null;
        if (module != null && module.description() != null && !module.description().isEmpty()) shownDescription = module;
        float reveal = Math.clamp(descriptionReveal.update(module != null ? 1 : 0, 26, 1, deltaTime), 0, 1);
        if (reveal <= 0.002f || shownDescription == null) return;
        String text = shownDescription.description();
        var size = renderer.text.measureWrapped(text, DESCRIPTION_FONT, DESCRIPTION_WIDTH - DESCRIPTION_PAD * 2);
        float lineHeight = renderer.text.lineHeight(DESCRIPTION_FONT);
        float cap = renderer.text.capHeight(DESCRIPTION_FONT);
        int lines = Math.max(1, Math.round(size.height() / lineHeight));
        float width = size.width() + DESCRIPTION_PAD * 2;
        float height = (lines - 1) * lineHeight + cap + DESCRIPTION_PAD * 2;
        float textOffset = DESCRIPTION_PAD + cap - renderer.text.ascent(DESCRIPTION_FONT);
        float x = Math.min(mouseX + 10, screenWidth() - width - 4);
        float y = mouseY + 12;
        if (y + height > screenHeight() - 4) y = mouseY - height - 6;
        float baseOpacity = renderer.opacity();
        renderer.opacity(baseOpacity * reveal);
        try {
            if (ThemeColors.shadows()) renderer.sdf.shadow(x, y + 4 * (1 - reveal), width, height, ClickGuiStyle.CARD_RADIUS - 2);
            renderer.sdf.roundedRect(x, y + 4 * (1 - reveal), width, height, ClickGuiStyle.CARD_RADIUS - 2, ClickGuiStyle.raised());
            renderer.text.drawWrapped(text, x + DESCRIPTION_PAD, y + 4 * (1 - reveal) + textOffset, DESCRIPTION_FONT,
                    DESCRIPTION_WIDTH - DESCRIPTION_PAD * 2, textColor());
        } finally {
            renderer.opacity(baseOpacity);
        }
    }

    private void drawPanel(Renderer2D renderer, Panel panel, float mouseX, float mouseY) {
        List<Row> rows = layout.rows(panel);
        float body = visibleBodyHeight(panel, rows);
        float top = panel.y - HEADER_HEIGHT;
        float height = HEADER_HEIGHT + body;
        float baseOpacity = renderer.opacity();
        try {
            if (ThemeColors.shadows()) renderer.sdf.shadow(panel.x, top, PANEL_WIDTH, height, PANEL_RADIUS);
            if (panel.category == Category.CONFIG || rows.isEmpty()) {
                renderer.sdf.roundedRect(panel.x, top, PANEL_WIDTH, height, PANEL_RADIUS, ClickGuiStyle.bodyFill());
                renderer.sdf.clippedRoundedRect(panel.x, top, PANEL_WIDTH, height, PANEL_RADIUS, ClickGuiStyle.headerFill(),
                        panel.x, top, panel.x + PANEL_WIDTH, panel.y);
            } else {
                background.draw(renderer, panel, rows, body);
            }
            float centerY = top + HEADER_HEIGHT / 2;
            var title = renderer.text.withFont(TextRenderer.Font.MEDIUM);
            String name = panel.category.title();
            title.draw(name, panel.x + EDGE + CATEGORY_ICON + CATEGORY_ICON_GAP, title.topInBox(centerY, 0, TITLE_FONT), TITLE_FONT,
                    ClickGuiStyle.TITLE);
            renderer.textures.icon(panel.category.icon(), panel.x + EDGE,
                    centerY - CATEGORY_ICON / 2, CATEGORY_ICON, ClickGuiStyle.TITLE);
            ClickGuiWidgets.chevron(renderer, headerArrowCenter(panel.x), centerY, HEADER_ARROW_HALF, HEADER_ARROW_RISE,
                    HEADER_ARROW_THICKNESS, panel.amount, ClickGuiStyle.TITLE);
            renderer.textures.icon(PIN_ICON, pinLeft(panel.x), centerY - PIN_ICON_SIZE / 2, PIN_ICON_SIZE,
                    mix(ClickGuiStyle.LABEL, PIN_ON, panel.pin));
            if (panel.category == Category.SCRIPTS) drawReload(renderer, panel, mouseX, mouseY);
            if (body > 0.5f) {
                try (var clip = clip(renderer, panel.x - 1, panel.y - 1, PANEL_WIDTH + 2, body + 2)) {
                    if (panel.category == Category.CONFIG) {
                        configPanel.shape(top, height, PANEL_RADIUS);
                        configPanel.render(renderer, panel.x, panel.y, PANEL_WIDTH, body, mouseX, mouseY, accent.getAsInt(),
                                value -> settled((float) value, panel.settle));
                    } else {
                        drawBody(renderer, panel, rows, body, mouseX, mouseY);
                    }
                }
            }
        } finally {
            renderer.opacity(baseOpacity);
        }
    }

    private void drawBody(Renderer2D renderer, Panel panel, List<Row> rows, float body, float mouseX, float mouseY) {
        if (rows.isEmpty()) return;
        float top = panel.y;
        float bottom = panel.y + body;
        try (var clip = clip(renderer, panel.x, top, PANEL_WIDTH, body);
             var shape = renderer.clips.pushRounded(panel.x, top - HEADER_HEIGHT, PANEL_WIDTH, HEADER_HEIGHT + body, PANEL_RADIUS)) {
            float view = bodyHeight(panel, rows);
            float content = layout.contentHeight(panel, rows);
            boolean grabbed = panel == scrolledPanel || onScrollbar(mouseX, mouseY, panel.x + PANEL_WIDTH, top, view, content);
            float scrollbarMouseX = mouseX;
            float scrollbarMouseY = mouseY;
            if (grabbed) {
                mouseX = -1;
                mouseY = -1;
            }
            for (ClickGuiRows.Block block : ClickGuiRows.blocks(rows)) {
                float y = panel.y - panel.scroll + block.y();
                if (y + block.height() <= top || y >= bottom) continue;
                background.modeBoxes(renderer, rows, block, panel.x, y);
                float rowY = y;
                for (int i = block.start(); i < block.end(); i++) {
                    Row row = rows.get(i);
                    if (rowY + row.height() > top && rowY < bottom) {
                        boolean hovered = inside(mouseX, mouseY, panel.x, rowY, PANEL_WIDTH, row.height())
                                && inside(mouseX, mouseY, panel.x, top, PANEL_WIDTH, body);
                        drawRow(renderer, row, panel.x, rowY, hovered, top, bottom);
                    }
                    rowY += row.height();
                }
            }
            boolean active = inside(scrollbarMouseX, scrollbarMouseY, panel.x, top, PANEL_WIDTH, body)
                    || !panel.scrolling.resting() || panel == scrolledPanel;
            float shown = Math.clamp(animate(panel.scrollbarMotion, active ? 1 : 0, 18), 0, 1);
            float hover = Math.clamp(animate(panel.scrollbarHover, grabbed ? 1 : 0, 20), 0, 1);
            scrollbar(renderer, panel.x + PANEL_WIDTH, top, view, content, panel.scroll, shown, hover);
        }
    }

    private void drawRow(Renderer2D renderer, Row row, float x, float y, boolean hovered, float viewportTop, float viewportBottom) {
        float active = row.setting() != null ? Math.clamp(animations.setting(row.setting()).visibility, 0, 1) : 1;
        float shown = animations.module(row.module()).shown;
        drawRowContent(renderer, row, x, y, hovered && active > 0.95f && shown > 0.95f, viewportTop, viewportBottom);
    }

    private void drawRowContent(Renderer2D renderer, Row row, float x, float y, boolean hovered,
                                float viewportTop, float viewportBottom) {
        if (row.spacer()) return;
        float top = Math.max(y, viewportTop);
        float bottom = Math.min(y + row.height(), viewportBottom);
        Setting<?> setting = row.setting();
        ModuleAnimation moduleAnimation = animations.module(row.module());
        SettingAnimation settingAnimation = setting == null ? null : animations.setting(setting);
        float hover;
        if (setting == null) {
            moduleAnimation.hover = moduleAnimation.hoverMotion.update(hovered ? 1 : 0, 20, 1, deltaTime);
            hover = moduleAnimation.hover;
        } else if (row.modeChoice() != null) {
            hover = animate(settingAnimation.modeHover.computeIfAbsent(row.modeChoice(), ignored -> new SpringAnimation()),
                    hovered ? 1 : 0, 18);
        } else {
            settingAnimation.hover = animate(settingAnimation.hoverMotion, hovered ? 1 : 0, 18);
            hover = settingAnimation.hover;
        }

        try (var rowClip = clip(renderer, x, top, PANEL_WIDTH, bottom - top)) {
            if (setting == null) {
                if (hovered) describedModule = row.module();
                drawModuleHeader(renderer, row, moduleAnimation, x, y);
            } else if (row.colorPicker()) {
                ClickGuiWidgets.colorPicker(renderer, (ColorSetting) setting, settingAnimation, x, y);
            } else if (row.modeChoice() != null) {
                boolean selected = ((ChoiceSetting) setting).selectedChoice().equals(row.modeChoice());
                label(renderer, row.modeChoice(), x + EDGE + MODE_TEXT_PAD, y + SETTING_ROW_HEIGHT / 2, SETTING_FONT,
                        selected ? accentColor() : mix(ClickGuiStyle.LABEL, textColor(), hover));
            } else if (setting instanceof ActionSetting) {
                label(renderer, setting.name(), x + EDGE, y + SETTING_ROW_HEIGHT / 2,
                        SETTING_FONT, AccentWave.text(ClickGuiStyle.text(), hover));
                label(renderer, "›", x + PANEL_WIDTH - EDGE - renderer.text.measure("›", FONT_SIZE).width(),
                        y + SETTING_ROW_HEIGHT / 2, FONT_SIZE, AccentWave.text());
            } else {
                drawSetting(renderer, setting, settingAnimation, x, y);
            }
        }
    }

    private float headerArrowCenter(float panelX) {
        return panelX + PANEL_WIDTH - EDGE - HEADER_ARROW_HALF;
    }

    private float arrowCenter(float rowX) {
        return rowX + PANEL_WIDTH - EDGE - ARROW_HALF;
    }

    private void drawModuleHeader(Renderer2D renderer, Row row, ModuleAnimation animation, float x, float y) {
        float centerY = y + ROW_HEIGHT / 2;
        float enabled = Math.clamp(animation.enabled, 0, 1);
        float hover = Math.clamp(animation.hover, 0, 1);
        float nameX = x + EDGE;
        int color = mix(mix(ClickGuiStyle.MODULE_IDLE, ClickGuiStyle.MODULE_HOVER, hover), ClickGuiStyle.TITLE, enabled);
        ClickGuiWidgets.chevron(renderer, arrowCenter(x), centerY, ARROW_HALF, ARROW_RISE, ARROW_THICKNESS, animation.open,
                color);
        float right = arrowCenter(x) - ARROW_HALF - KEY_GAP;
        if (row.module().bind().get() != -1) {
            String key = fitLabel(renderer, row.module().bind().displayValue(), KEY_FONT, 40);
            float keyWidth = renderer.text.measure(key, KEY_FONT).width() + KEY_PAD * 2;
            float keyLeft = right - keyWidth;
            renderer.sdf.roundedRect(keyLeft, centerY - KEY_HEIGHT / 2, keyWidth, KEY_HEIGHT, 4.5f,
                    ClickGuiStyle.CONTROL);
            label(renderer, key, keyLeft + KEY_PAD, centerY, KEY_FONT, ClickGuiStyle.KEY_TEXT);
            right = keyLeft - KEY_GAP;
        }
        String name = fitLabel(renderer.text, row.module().name(), MODULE_FONT_SIZE, right - nameX - 4);
        renderer.text.draw(name, nameX, renderer.text.topInBox(centerY, 0, MODULE_FONT_SIZE), MODULE_FONT_SIZE, color);
    }

    private String getSettingValue(Setting<?> setting) {
        if (setting == binding) return "Press input...";
        if (setting instanceof BooleanSetting || setting instanceof ColorSetting) return "";
        if (setting instanceof IntSetting slider) return slider.displayValue(animations.setting(setting).fraction);
        return setting.displayValue();
    }

    private void drawSetting(Renderer2D renderer, Setting<?> setting, SettingAnimation animation, float x, float y) {
        float centerY = y + SETTING_ROW_HEIGHT / 2;
        if (layout.chips(setting)) {
            Chips.draw(renderer, (ChoiceSetting) setting, animations.setting(setting).chipMotion, x, centerY, deltaTime);
            return;
        }
        if (setting instanceof StringSetting text) {
            inputs.drawText(renderer, text, x, y, deltaTime);
            return;
        }
        float left = x + EDGE;
        float right = x + PANEL_WIDTH - EDGE;
        int text = textColor();
        int primary = ARGB.opaque(ThemeColors.primary());
        if (setting instanceof ChoiceSetting) {
            label(renderer, fitLabel(renderer, setting.name(), SETTING_FONT, right - left), left, y + MODE_LABEL / 2,
                    SETTING_FONT, ClickGuiStyle.LABEL);
            float boxCenter = y + MODE_LABEL + SETTING_ROW_HEIGHT / 2;
            label(renderer, fitLabel(renderer, getSettingValue(setting), SETTING_FONT,
                    right - left - MODE_TEXT_PAD * 2 - MODE_ARROW_SPACE), left + MODE_TEXT_PAD, boxCenter, SETTING_FONT, text);
            ClickGuiWidgets.chevron(renderer, right - MODE_TEXT_PAD - 3.5f, boxCenter, 3.5f, 1.9f, 1.3f, animation.dropdown, text);
            return;
        }
        boolean editing = inputs.editing(setting);
        String value = setting instanceof BooleanSetting || setting instanceof ColorSetting ? ""
                : fitLabel(renderer, getSettingValue(setting), SETTING_FONT, (right - left) * 0.5f);
        float valueWidth = renderer.text.measure(value, SETTING_FONT).width();
        float reserved = setting instanceof BooleanSetting ? ClickGuiWidgets.SWITCH_WIDTH + 6
                : setting instanceof ColorSetting ? ClickGuiWidgets.SWATCH_WIDTH + 6
                : editing ? inputs.sliderTextWidth(renderer) + 6
                : valueWidth + 6;
        float lit = setting instanceof BooleanSetting ? Math.clamp(animation.enabled, 0, 1) : 0;
        label(renderer, fitLabel(renderer, setting.name(), SETTING_FONT, right - left - reserved), left, centerY, SETTING_FONT,
                mix(ClickGuiStyle.LABEL, textColor(), lit));
        if (setting instanceof BooleanSetting) {
            ClickGuiWidgets.toggleSwitch(renderer, right, centerY, animation.enabled, animation.enabledMotion.velocity());
        } else if (setting instanceof ColorSetting color) {
            ClickGuiWidgets.swatch(renderer, right, centerY, color);
        } else if (editing) {
            inputs.drawSlider(renderer, right, centerY);
        } else {
            animation.valueLeft = right - valueWidth;
            label(renderer, value, animation.valueLeft, centerY, SETTING_FONT,
                    setting instanceof BindSetting ? ClickGuiStyle.muted() : text);
        }
        if (setting instanceof SliderSetting) {
            float width = right - left;
            float trackY = y + SLIDER_TRACK_Y;
            float fill = width * Math.clamp(animation.fraction, 0, 1);
            float half = SLIDER_TRACK / 2;
            renderer.sdf.roundedRect(left, trackY - half, width, SLIDER_TRACK, half, ClickGuiStyle.SLIDER_BACK);
            if (fill > 0) renderer.sdf.roundedRect(left, trackY - half, fill, SLIDER_TRACK, half,
                    mix(ClickGuiStyle.SLIDER_BACK, primary, SLIDER_FILL_STRENGTH));
            float knobX = Math.clamp(left + fill, left + SLIDER_KNOB, right - SLIDER_KNOB);
            renderer.sdf.circle(knobX, trackY, SLIDER_KNOB, primary);
        }
    }

    private void startEditingText(StringSetting setting) {
        configPanel.unfocus();
        inputs.stopSlider(true);
        if (search != null) search.unfocus();
        inputs.startText(setting);
    }

    private void updateColor(float x, float y) {
        for (ClickGuiRows.Placed placed : ClickGuiRows.placed(colorPanel, layout.rows(colorPanel))) {
            Row row = placed.row();
            if (row.setting() == draggedColor && row.colorPicker()) {
                float position = Math.clamp((x - colorPanel.x - EDGE) / ClickGuiWidgets.COLOR_FIELD_WIDTH, 0, 1);
                if (draggingHue) {
                    draggedColor.select(position, draggedColor.saturation(), draggedColor.brightness());
                } else {
                    float vertical = Math.clamp((y - placed.y() - 4) / ClickGuiWidgets.COLOR_FIELD_HEIGHT, 0, 1);
                    draggedColor.select(draggedColor.hue(), position, 1 - vertical);
                }
                return;
            }
        }
    }

    private boolean clickColorTool(ColorSetting color, float panelX, float rowY, float x, float y) {
        float top = ClickGuiWidgets.toolsTop(rowY);
        if (y < top || y >= top + ClickGuiWidgets.TOOL_HEIGHT) return false;
        var keyboard = Minecraft.getInstance().keyboardHandler;
        for (int index = 0; color.dual() && index < 2; index++) {
            if (inside(x, y, ClickGuiWidgets.colorChipLeft(panelX, index), top, ClickGuiWidgets.TOOL_WIDTH, ClickGuiWidgets.TOOL_HEIGHT)) {
                color.edit(index);
                return true;
            }
        }
        if (inside(x, y, ClickGuiWidgets.rainbowLeft(panelX), top, ClickGuiWidgets.TOOL_WIDTH, ClickGuiWidgets.TOOL_HEIGHT)) {
            color.toggleRainbow();
        } else if (inside(x, y, ClickGuiWidgets.copyLeft(panelX), top, ClickGuiWidgets.TOOL_WIDTH, ClickGuiWidgets.TOOL_HEIGHT)) {
            keyboard.setClipboard(color.displayValue());
        } else if (inside(x, y, ClickGuiWidgets.pasteLeft(panelX), top, ClickGuiWidgets.TOOL_WIDTH, ClickGuiWidgets.TOOL_HEIGHT)) {
            pasteColor(color, keyboard.getClipboard());
        }
        return true;
    }

    private static void pasteColor(ColorSetting color, String clipboard) {
        String hex = clipboard.trim().replaceFirst("^(#|0[xX])", "");
        if (hex.length() != 6) return;
        try {
            color.selectRgb(Integer.parseInt(hex, 16));
        } catch (NumberFormatException ignored) {
        }
    }

    private float bodyHeight(Panel panel, List<Row> rows) {
        float limit = Math.max(0, Math.min(maxBodyHeight(), screenHeight() - panel.y));
        float content = panel.category == Category.CONFIG ? configPanel.contentHeight() : layout.contentHeight(panel, rows);
        return Math.min(content, limit);
    }

    private float visibleBodyHeight(Panel panel, List<Row> rows) {
        return bodyHeight(panel, rows) * panel.amount;
    }

    private float maxScroll(Panel panel, List<Row> rows) {
        return Math.max(0, layout.contentHeight(panel, rows) - bodyHeight(panel, rows));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) return true;
        float x = guiMouseX(event.x());
        float y = guiMouseY(event.y());
        inputs.stopText();
        if (searchVisible()) {
            if (binding == null && search.contains(x, y)) {
                inputs.stopSlider(true);
                configPanel.unfocus();
                if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) search.clear();
                search.focus();
                return true;
            }
            search.unfocus();
        }
        if (inputs.clickSlider(x, y)) return true;
        inputs.stopSlider(true);
        if (binding != null) {
            binding.bindMouse(event.button());
            binding = null;
            return true;
        }
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_MIDDLE) {
            describing = true;
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT) configPanel.unfocus();
        for (int i = panels.size() - 1; i >= 0; i--) {
            Panel panel = panels.get(i);
            List<Row> rows = layout.rows(panel);
            float height = visibleBodyHeight(panel, rows);
            if (!inside(x, y, panel.x, panel.y - HEADER_HEIGHT, PANEL_WIDTH, HEADER_HEIGHT + height)) continue;
            raise(panel);
            if (y < panel.y) {
                if (button == InputConstants.MOUSE_BUTTON_LEFT && panel.category == Category.SCRIPTS && onReload(panel, x, y)) {
                    reloads++;
                    reloadScripts();
                    clock.reset();
                } else if (button == InputConstants.MOUSE_BUTTON_LEFT && x >= pinLeft(panel.x) - 2
                        && x <= pinLeft(panel.x) + PIN_ICON_SIZE + 2) {
                    panel.pinned = !panel.pinned;
                    raise(panel);
                } else if (button == InputConstants.MOUSE_BUTTON_RIGHT
                        || button == InputConstants.MOUSE_BUTTON_LEFT
                        && Math.abs(x - headerArrowCenter(panel.x)) <= HEADER_ARROW_HALF + 4) {
                    panel.open = !panel.open;
                } else if (button == InputConstants.MOUSE_BUTTON_LEFT && !panel.pinned) {
                    draggedPanel = panel;
                    dragX = x - panel.x;
                    dragY = y - panel.y;
                }
                return true;
            }
            if (!panel.open) return true;
            if (panel.category == Category.CONFIG) {
                configPanel.mouseClicked(x, y, button);
                return true;
            }
            float view = bodyHeight(panel, rows);
            float content = layout.contentHeight(panel, rows);
            if (button == InputConstants.MOUSE_BUTTON_LEFT && onScrollbar(x, y, panel.x + PANEL_WIDTH, panel.y, view, content)) {
                scrolledPanel = panel;
                scrollGrab = scrollbarGrab(y, panel.y, view, content, panel.scroll);
                dragScroll(y);
                return true;
            }
            for (ClickGuiRows.Placed placed : ClickGuiRows.placed(panel, rows)) {
                Row row = placed.row();
                float rowY = placed.y();
                if (y >= rowY && y < rowY + row.height()) {
                    clickRow(row, panel, rowY, x, y, button);
                    return true;
                }
            }
            return true;
        }
        return false;
    }

    private void clickRow(Row row, Panel panel, float rowY, float x, float y, int button) {
        if (row.spacer()) return;
        Module module = row.module();
        if (row.setting() == null) {
            boolean onArrow = !module.settings().isEmpty() && Math.abs(x - arrowCenter(panel.x)) <= ARROW_HALF + 4;
            if (button == InputConstants.MOUSE_BUTTON_LEFT && !onArrow) {
                ModuleAnimation animation = animations.module(module);
                animation.rippleX = Math.clamp((x - panel.x) / PANEL_WIDTH, 0, 1);
                animation.rippleY = Math.clamp((y - rowY) / ROW_HEIGHT, 0, 1);
                module.toggle();
            } else if (!module.settings().isEmpty()
                    && (button == InputConstants.MOUSE_BUTTON_RIGHT || button == InputConstants.MOUSE_BUTTON_LEFT)) {
                if (!expanded.remove(module)) expanded.add(module);
            }
            return;
        }
        Setting<?> setting = row.setting();
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !expanded.contains(module) || !setting.isVisible()
                || animations.setting(setting).visibility <= 0.95f || animations.module(module).open <= 0.95f) {
            return;
        }
        if (setting instanceof ColorSetting color) {
            if (!row.colorPicker()) {
                if (!expandedColors.remove(color)) expandedColors.add(color);
                return;
            }
            if (animations.setting(color).dropdown < 0.95f || !expandedColors.contains(color)) return;
            if (clickColorTool(color, panel.x, rowY, x, y)) return;
            float fieldX = panel.x + EDGE;
            float hueTop = rowY + 4 + ClickGuiWidgets.COLOR_FIELD_HEIGHT + ClickGuiWidgets.HUE_GAP;
            if (inside(x, y, fieldX, rowY + 4, ClickGuiWidgets.COLOR_FIELD_WIDTH, ClickGuiWidgets.COLOR_FIELD_HEIGHT)
                    || inside(x, y, fieldX, hueTop, ClickGuiWidgets.COLOR_FIELD_WIDTH, ClickGuiWidgets.HUE_HEIGHT)) {
                draggedColor = color;
                colorPanel = panel;
                draggingHue = y >= hueTop;
                updateColor(x, y);
            }
        } else if (setting instanceof ChoiceSetting mode && layout.chips(setting)) {
            for (int chip = 0; chip < mode.choices().size(); chip++) {
                float chipX = Chips.left(mode, panel.x, chip);
                if (x >= chipX && x < chipX + Chips.width(mode)) mode.selectChoice(mode.choices().get(chip));
            }
        } else if (setting instanceof ChoiceSetting mode) {
            if (row.modeChoice() == null) {
                if (!expandedModes.remove(setting)) expandedModes.add(setting);
            } else if (animations.setting(setting).dropdown >= 0.95f && expandedModes.contains(setting)) {
                mode.selectChoice(row.modeChoice());
                expandedModes.remove(setting);
            }
        } else if (setting instanceof BindSetting bind) {
            binding = bind;
            capturedBindKey = -1;
            configPanel.unfocus();
        } else if (setting instanceof IntSetting slider && y < rowY + SETTING_ROW_HEIGHT
                && x >= animations.setting(slider).valueLeft - 4) {
            configPanel.unfocus();
            inputs.startSlider(slider, x);
        } else if (setting instanceof StringSetting text) {
            startEditingText(text);
        } else if (setting instanceof SliderSetting slider) {
            draggedSlider = slider;
            sliderX = panel.x;
            updateSlider(x);
        } else {
            setting.cycle();
            animations.setting(setting).pulse = 1;
            animations.setting(setting).pulseMotion.reset(1);
        }
    }

    private void updateSlider(float x) {
        float target = Math.clamp((x - sliderX - EDGE) / (PANEL_WIDTH - EDGE * 2), 0, 1);
        draggedSlider.setFraction(target);
        animations.setting((Setting<?>) draggedSlider).sliderTarget = target;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (closing) return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        float x = guiMouseX(event.x());
        float y = guiMouseY(event.y());
        if (draggedColor != null) {
            updateColor(x, y);
            return true;
        }
        if (draggedSlider != null) {
            updateSlider(x);
            return true;
        }
        if (draggedPanel != null) {
            dragPanel(x, y);
            return true;
        }
        if (scrolledPanel != null) {
            dragScroll(y);
            return true;
        }
        return configPanel.dragScroll(y);
    }

    private void dragScroll(float y) {
        List<Row> rows = layout.rows(scrolledPanel);
        float scroll = scrollbarScroll(y, scrollGrab, scrolledPanel.y, bodyHeight(scrolledPanel, rows),
                layout.contentHeight(scrolledPanel, rows));
        scrolledPanel.scrolling.set(scroll, maxScroll(scrolledPanel, rows));
    }

    private void dragPanel(float x, float y) {
        draggedPanel.targetX = x - dragX;
        draggedPanel.targetY = y - dragY;
        clampPanel(draggedPanel);
    }

    private void clampPanel(Panel panel) {
        float maxX = Math.max(0, screenWidth() - PANEL_WIDTH);
        float minY = HEADER_HEIGHT;
        float maxY = Math.max(minY, screenHeight());
        panel.targetX = Math.clamp(panel.targetX, 0, maxX);
        panel.targetY = Math.clamp(panel.targetY, minY, maxY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE) describing = false;
        if (closing) return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (draggedSlider != null) updateSlider(guiMouseX(event.x()));
        boolean configScroll = configPanel.releaseScroll();
        boolean handled = draggedPanel != null || draggedSlider != null || draggedColor != null
                || scrolledPanel != null || configScroll;
        draggedPanel = null;
        scrolledPanel = null;
        draggedSlider = null;
        draggedColor = null;
        colorPanel = null;
        return handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (closing) return true;
        boolean control = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        if (control || draggedPanel != null) {
            if (vertical != 0) {
                float steps = Math.round(targetResizeScale / RESIZE_STEP) + Math.signum((float) vertical);
                targetResizeScale = Math.clamp(steps * RESIZE_STEP, 0.5f, 2.5f);
            }
            return true;
        }
        float x = guiMouseX(mouseX);
        float y = guiMouseY(mouseY);
        for (int i = panels.size() - 1; i >= 0; i--) {
            Panel panel = panels.get(i);
            List<Row> rows = layout.rows(panel);
            if (!inside(x, y, panel.x, panel.y, PANEL_WIDTH, visibleBodyHeight(panel, rows))) continue;
            if (!panel.open) return true;
            if (panel.category == Category.CONFIG) {
                configPanel.mouseScrolled(x, y, vertical);
            } else {
                panel.scrolling.push(-(float) vertical * ROW_HEIGHT * 2, maxScroll(panel, rows));
            }
            return true;
        }
        return false;
    }

    private float snapToPixel(float value) {
        float pixels = (float) minecraft.getWindow().getGuiScale() * scale();
        return Math.round(value * pixels) / pixels;
    }

    private float animateLayout(SpringAnimation motion, float target, float speed) {
        return Math.clamp(motion.update(target, speed * 1.4f, 1, deltaTime), 0, 1);
    }

    private float animate(SpringAnimation motion, float target, float speed) {
        return motion.update(target, speed, deltaTime);
    }

    public void tickClosedAnimations() {
        if (open) return;
        deltaTime = clock.nextDelta();
        updateAnimations();
    }

    private void updateAnimations() {
        for (Module module : manager.modules()) {
            ModuleAnimation animation = animations.module(module);
            if (!open) animation.hover = animate(animation.hoverMotion, 0, 18);
            animation.open = Math.clamp(animation.openMotion.update(expanded.contains(module) ? 1 : 0, 28, 1, deltaTime), 0, 1);
            boolean match = !searchVisible() || search.matches(module);
            animation.shown = Math.clamp(animate(animation.shownMotion, match ? 1 : 0, 28), 0, 1);
            animation.enabled = animation.enabledMotion.update(module.isEnabled() ? 1 : 0, 20, 1, deltaTime);
            animation.updateRipples(module.isEnabled(), deltaTime / RIPPLE_SECONDS);
            for (Setting<?> setting : module.settings()) {
                updateSettingAnimation(setting);
            }
        }
        boolean resizing = resizeScale != targetResizeScale;
        for (Panel panel : panels) {
            panel.amount = animateLayout(panel.amountMotion, panel.open ? 1 : 0, 20);
            panel.pin = Math.clamp(animate(panel.pinMotion, panel.pinned ? 1 : 0, 20), 0, 1);
            float scroll = panel.scrolling.update(maxScroll(panel, layout.rows(panel)), deltaTime);
            boolean moving = resizing || panel == draggedPanel || !panel.scrolling.resting()
                    || panel.category == Category.CONFIG && configPanel.moving();
            if (moving) panel.settleMotion.reset(0);
            else panel.settleMotion.update(1, 24, deltaTime);
            panel.settle = panel.settleMotion.value();
            panel.x = settled(panel.targetX, panel.settle);
            panel.y = settled(panel.targetY, panel.settle);
            panel.scroll = settled(scroll, panel.settle);
        }
    }

    private float settled(float value, float settle) {
        return value + (snapToPixel(value) - value) * settle;
    }

    private void updateSettingAnimation(Setting<?> setting) {
        SettingAnimation state = animations.setting(setting);
        state.visibility = Math.clamp(animate(state.visibilityMotion, setting.isVisible() ? 1 : 0, 28), 0, 1);
        if (!setting.isVisible()) {
            expandedModes.remove(setting);
            expandedColors.remove(setting);
            if (binding == setting) binding = null;
            if (draggedSlider == setting) draggedSlider = null;
            if (draggedColor == setting) {
                draggedColor = null;
                colorPanel = null;
            }
        }
        if (!open) {
            state.hover = animate(state.hoverMotion, 0, 18);
            state.modeHover.values().forEach(hover -> animate(hover, 0, 18));
        }
        state.dropdown = animateLayout(state.dropdownMotion,
                (setting instanceof ChoiceSetting && expandedModes.contains(setting)
                        || setting instanceof ColorSetting color && expandedColors.contains(color)) ? 1 : 0, 20);
        if (state.dropdown == 0) state.modeHover.clear();
        state.enabled = state.enabledMotion.update(setting instanceof BooleanSetting toggle && toggle.get() ? 1 : 0,
                20, 1, deltaTime);
        if (setting instanceof SliderSetting slider) {
            float target = draggedSlider == slider ? state.sliderTarget : slider.fraction();
            state.fraction = state.fractionMotion.update(target, draggedSlider == slider ? 32 : 26, deltaTime);
        }
        if (setting instanceof ColorSetting color) {
            state.hue = animate(state.hueMotion, color.hue(), 24);
            state.saturation = animate(state.saturationMotion, color.saturation(), 24);
            state.brightness = animate(state.brightnessMotion, color.brightness(), 24);
        }
        state.pulse = animate(state.pulseMotion, 0, 12);
    }

    private void reloadScripts() {
        List<Module> before = manager.modules().stream().filter(Script::owns).toList();
        Paradox.SCRIPTS.load();
        Map<String, Module> after = new HashMap<>();
        for (Module module : manager.modules()) {
            if (Script.owns(module)) after.put(module.configKey(), module);
        }
        for (Module old : before) {
            Module now = after.get(old.configKey());
            if (now == old) continue;
            if (expanded.remove(old) && now != null) expanded.add(now);
            for (Setting<?> setting : old.settings()) {
                Setting<?> match = now == null ? null : GuiAnimations.counterpart(now, setting);
                if (expandedModes.remove(setting) && match != null) expandedModes.add(match);
                if (setting instanceof ColorSetting color && expandedColors.remove(color)
                        && match instanceof ColorSetting next) expandedColors.add(next);
                if (binding == setting) binding = null;
            }
            animations.replace(old, now);
            inputs.forget(old);
        }
    }

    private float pinLeft(float panelX) {
        return headerArrowCenter(panelX) - HEADER_ARROW_HALF - PIN_GAP - PIN_ICON_SIZE;
    }

    private float reloadLeft(float panelX) {
        return pinLeft(panelX) - PIN_GAP - PIN_ICON_SIZE;
    }

    private boolean onReload(Panel panel, float x, float y) {
        float top = panel.y - HEADER_HEIGHT / 2 - PIN_ICON_SIZE / 2;
        return inside(x, y, reloadLeft(panel.x) - RELOAD_HIT, top - RELOAD_HIT,
                PIN_ICON_SIZE + RELOAD_HIT * 2, PIN_ICON_SIZE + RELOAD_HIT * 2);
    }

    private void drawReload(Renderer2D renderer, Panel panel, float mouseX, float mouseY) {
        float hover = Math.clamp(animate(reloadHover, onReload(panel, mouseX, mouseY) ? 1 : 0, 20), 0, 1);
        float turn = animate(reloadSpin, reloads, 14);
        float left = reloadLeft(panel.x);
        float top = panel.y - HEADER_HEIGHT / 2 - PIN_ICON_SIZE / 2;
        var pose = renderer.graphics().pose();
        pose.pushMatrix();
        pose.translate(left + PIN_ICON_SIZE / 2, top + PIN_ICON_SIZE / 2);
        pose.rotate(turn * Mth.TWO_PI);
        pose.translate(-left - PIN_ICON_SIZE / 2, -top - PIN_ICON_SIZE / 2);
        renderer.textures.icon(RELOAD_ICON, left, top, PIN_ICON_SIZE, mix(ClickGuiStyle.LABEL, PIN_ON, hover));
        pose.popMatrix();
    }

    private void raise(Panel panel) {
        panels.remove(panel);
        int index = panels.size();
        if (!panel.pinned) {
            while (index > 0 && panels.get(index - 1).pinned) index--;
        }
        panels.add(index, panel);
    }

    private Panel panelAt(float x, float y) {
        for (int i = panels.size() - 1; i >= 0; i--) {
            Panel panel = panels.get(i);
            if (inside(x, y, panel.x, panel.y - HEADER_HEIGHT, PANEL_WIDTH, HEADER_HEIGHT + visibleBodyHeight(panel, layout.rows(panel)))) {
                return panel;
            }
        }
        return null;
    }

    boolean contains(double mouseX, double mouseY) {
        float x = guiMouseX(mouseX);
        float y = guiMouseY(mouseY);
        return panelAt(x, y) != null || searchVisible() && search.contains(x, y);
    }

    public void cleanViewBackground(Screen screen) {
        cleanViewBackground = screen;
    }

    public void returnTo(Screen screen) {
        returnTo = screen;
    }

    public static Screen under(Screen screen) {
        return screen instanceof ClickGuiScreen gui ? gui.returnTo : screen;
    }

    public static boolean keepsBehind(Screen old, Screen next) {
        Screen behind = next instanceof HudEditorScreen editor ? editor.returnTo() : next instanceof ClickGuiScreen ? under(next) : null;
        return old == behind && !(old instanceof AbstractContainerScreen<?>);
    }

    public Screen hosted() {
        return hosted;
    }

    public void host(Screen next) {
        if (next == null && (hosted == null && !ClickGuiModule.loading(returnTo) || hosted instanceof DeathScreen && dead())) return;
        dropBehind();
        if (next != null) next.init(width, height);
        hosted = next;
        returnTo = next;
        cleanViewBackground = next;
    }

    private void dropBehind() {
        Screen dropped = takeReturn();
        if (dropped != null) dropped.removed();
    }

    private boolean dead() {
        return minecraft.player != null && minecraft.player.isDeadOrDying();
    }

    private Screen takeReturn() {
        Screen back = returnTo;
        returnTo = null;
        hosted = null;
        return back;
    }

    private void tickUnder() {
        if (hosted instanceof DeathScreen && !dead()) host(null);
        if (hosted != null || returnTo != null && !(returnTo instanceof AbstractContainerScreen<?>)) returnTo.tick();
    }

    private void releaseDrags() {
        draggedPanel = null;
        scrolledPanel = null;
        configPanel.releaseScroll();
        draggedSlider = null;
        draggedColor = null;
        colorPanel = null;
        binding = null;
    }

    @Override
    public void onClose() {
        if (!open || closing) return;
        closing = true;
        releaseDrags();
        if (owner != null) owner.setEnabled(false);
        if (afterClose == null && returnTo == null && !overlay && minecraft.gui.screen() == this) detach();
    }

    private void detach() {
        detached = true;
        minecraft.gui.setScreen(null);
    }

    public void extractDetached(GuiGraphicsExtractor graphics) {
        if (!detached) return;
        extractRenderState(graphics);
        if (windowPop.value() > CLOSED) return;
        detached = false;
        resetClosed();
    }

    @Override
    public void tick() {
        super.tick();
        tickUnder();
        if (!closing || windowPop.value() > CLOSED) return;
        Runnable action = afterClose;
        afterClose = null;
        if (action != null) {
            action.run();
        } else if (minecraft.gui.screen() == this) {
            minecraft.gui.setScreen(takeReturn());
        }
    }

    @Override
    public void removed() {
        inputs.stopSlider(false);
        inputs.stopText();
        if (search != null) search.reset();
        capturedBindKey = -1;
        configPanel.unfocus();
        releaseDrags();
        dropBehind();
        if (!detached) resetClosed();
        super.removed();
    }

    private void resetClosed() {
        open = false;
        closing = false;
        afterClose = null;
        windowPop.reset(0);
        if (owner != null) owner.setEnabled(false);
    }

    public boolean reopen() {
        if (!open) return false;
        closing = false;
        afterClose = null;
        return true;
    }

    public boolean isBinding() {
        return binding != null;
    }

    public boolean isTyping() {
        return binding != null || capturedBindKey != -1 || inputs != null && inputs.typing()
                || search != null && search.focused()
                || configPanel != null && configPanel.focused();
    }

    public boolean isOpen() {
        return open;
    }

    public boolean isClosing() {
        return closing;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (closing) return true;
        if (event.key() == capturedBindKey) return true;
        if (inputs.keyPressed(event)) return true;
        if (binding != null) {
            capturedBindKey = event.key();
            boolean escape = event.key() == InputConstants.KEY_ESCAPE;
            if (!escape || owner == null || binding != owner.bind()) {
                boolean clear = escape || event.key() == InputConstants.KEY_BACKSPACE;
                binding.bind(clear ? -1 : event.key());
            }
            binding = null;
            return true;
        }
        if (configPanel.focused()) {
            return configPanel.keyPressed(event) || super.keyPressed(event);
        }
        if (searchVisible()) {
            if (search.focused()) return search.keyPressed(event);
            if (event.key() == InputConstants.KEY_F && event.hasControlDown()) {
                search.focus();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (event.key() == capturedBindKey) {
            capturedBindKey = -1;
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (closing || binding != null || capturedBindKey != -1) return true;
        if (inputs.typing()) return inputs.charTyped(event);
        if (configPanel.focused()) return configPanel.charTyped(event);
        if (searchVisible() && search.focused()) return search.charTyped(event);
        return super.charTyped(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
