package cc.swelink.systems.modules.client;

import cc.swelink.events.EventHandler;
import cc.swelink.events.InputEvent;
import cc.swelink.events.OverlayRenderEvent;
import cc.swelink.gui.screens.ClickGuiScreen;
import cc.swelink.gui.screens.HudEditorScreen;
import cc.swelink.mixin.KeyMappingAccessor;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.Theme;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ColorSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.ModuleManager;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.GenericWaitingScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Input;

import java.util.Arrays;
import java.util.stream.Stream;


public class ClickGuiModule extends Module {
    private static final String CUSTOM = "Custom";
    private static final String GRADIENT = "Gradient";

    private final boolean Bypass = true;

    private final ModeSetting theme = addSetting(new ModeSetting("Theme", Theme.PARADOX.title,
            Stream.concat(Arrays.stream(Theme.values()).map(value -> value.title), Stream.of(CUSTOM, GRADIENT)).toArray(String[]::new)));
    private final ColorSetting colors = addSetting(new ColorSetting("Colors", Theme.PARADOX.primary, Theme.PARADOX.secondary));
    private final ModeSetting font = addSetting(new ModeSetting("Font", TextRenderer.Family.INTER.title,
            Arrays.stream(TextRenderer.Family.values()).map(value -> value.title).toArray(String[]::new))
            .onChanged(choice -> TextRenderer.family(TextRenderer.Family.named(choice))));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final BooleanSetting shadows = addSetting(new BooleanSetting("Shadows", true));
    private final ClickGuiScreen screen;
    private final ModuleManager manager;
    private boolean returning;
    private boolean reopenAfterLoading;
    private boolean restoring;

    public ClickGuiModule(ModuleManager manager) {
        super("ClickGUI", "Click the gui", Category.CLIENT);
        this.manager = manager;
        screen = new ClickGuiScreen(manager, this, this::accentColor);
        bind().bind(InputConstants.KEY_RSHIFT);
        colors.visibleWhen(() -> custom() || gradient());
        colors.dualWhen(() -> true);
    }

    public void returnFromHudEditor() {
        returning = true;
        try {
            if (isEnabled()) onEnable();
            else setEnabled(true);
        } finally {
            returning = false;
        }
    }

    public void openHudEditor() {
        var gui = Minecraft.getInstance().gui;
        var current = gui.screen();
        if (current == screen) {
            screen.openHudEditor();
        } else if (!(current instanceof HudEditorScreen)) {
            gui.setScreen(new HudEditorScreen(manager, this::accentColor,
                    current != null && restorable(current) ? current : null, false));
        }
    }

    @Override
    protected void onEnable() {
        var gui = Minecraft.getInstance().gui;
        var current = gui.screen();
        if (current instanceof HudEditorScreen editor && !returning) {
            setEnabled(false);
            editor.exit();
            return;
        }
        if (current == screen && screen.reopen()) return;
        if (current instanceof HudEditorScreen editor) {
            screen.returnTo(editor.returnTo());
            screen.cleanViewBackground(editor.returnTo());
        } else if (current != screen) {
            screen.returnTo(!restoring && restorable(current) ? current : null);
            screen.cleanViewBackground(restoring ? null : current);
        }
        gui.setScreen(screen);
    }

    public boolean keepOpen(Screen current, Screen next) {
        if (current == screen && screen.isOpen() && !screen.isClosing()) {
            if (next == null) return true;
            reopenAfterLoading = next instanceof LevelLoadingScreen;
            return false;
        }
        if (!reopenAfterLoading || next == screen || next instanceof LevelLoadingScreen) return false;
        reopenAfterLoading = false;
        if (next != null || Minecraft.getInstance().player == null) return false;
        reopenOverWorld();
        return true;
    }

    private void reopenOverWorld() {
        restoring = true;
        try {
            if (isEnabled()) onEnable();
            else setEnabled(true);
        } finally {
            restoring = false;
        }
    }

    public boolean canOpenOver(Screen current) {
        return !(current instanceof ChatScreen || current instanceof LevelLoadingScreen || current instanceof ConnectScreen
                || current instanceof ProgressScreen || current instanceof GenericMessageScreen
                || current instanceof GenericWaitingScreen || current.getFocused() instanceof EditBox);
    }

    private static boolean restorable(Screen current) {
        return !(current instanceof AbstractContainerScreen<?>) || current instanceof InventoryScreen
                || current instanceof CreativeModeInventoryScreen;
    }

    @Override
    protected void onDisable() {
        if (screen.isOpen() && Minecraft.getInstance().gui.screen() == screen) {
            screen.onClose();
        }
    }



    public ModeSetting animation() {
        return animation;
    }

    public boolean shadows() {
        return shadows.get();
    }

    public Theme theme() {
        return Theme.named(theme.get());
    }

    public int primary() {
        if (gradient()) return ThemeColors.wave(colors.color(0), colors.color(1), 0, ThemeColors.wavePhase());
        return custom() ? colors.color(0) : theme().primary;
    }

    public int secondary() {
        if (gradient()) return ThemeColors.wave(colors.color(0), colors.color(1), 0, ThemeColors.wavePhase() + (float) Math.PI);
        return custom() ? colors.color(1) : theme().secondary;
    }

    public int accentColor() {
        return primary();
    }

    private boolean custom() {
        return theme.get().equals(CUSTOM);
    }

    private boolean gradient() {
        return theme.get().equals(GRADIENT);
    }

    public boolean isBinding() {
        return screen.isBinding();
    }

    public void tickAnimations() {
        screen.tickClosedAnimations();
    }

    private Input guiMovement(Minecraft client, Input input) {
        if (client.gui.screen() != screen) return input;
        var options = client.options;
        for (var mapping : new KeyMapping[]{options.keyUp, options.keyDown, options.keyLeft, options.keyRight,
                options.keyJump, options.keyShift, options.keySprint}) {
            mapping.setDown(!screen.isTyping() && held(mapping));
        }
        if (screen.isTyping()) return input;
        return new Input(held(options.keyUp), held(options.keyDown), held(options.keyLeft), held(options.keyRight),
                held(options.keyJump), held(options.keyShift), held(options.keySprint));
    }

    private static boolean held(KeyMapping mapping) {
        var key = ((KeyMappingAccessor) mapping).paradox$getBoundKey();
        return key.getType() == InputConstants.Type.KEYBOARD && InputConstants.isKeyDown(key.getValue());
    }

    @Override
    protected boolean alwaysListening() {
        return true;
    }

    @EventHandler(priority = 0)
    private void onInput(InputEvent event) {
        event.input(guiMovement(event.client(), event.input()));
    }

    @EventHandler
    private void onOverlayRender(OverlayRenderEvent event) {
        screen.extractDetached(event.graphics());
    }
}
