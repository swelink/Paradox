package cc.swelink.gui.screens;

import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.ModuleManager;
import cc.swelink.systems.modules.client.ClickGuiModule;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.IntSupplier;


public final class HudEditorScreen extends Screen {
    private final ModuleManager manager;
    private final HudChatOverlay overlay;
    private static ClickGuiScreen hudPanel;
    private boolean panelDragging;
    private boolean returning;
    private final Screen returnTo;
    private final boolean switched;

    public HudEditorScreen(ModuleManager manager, IntSupplier accent, Screen returnTo, boolean switched) {
        super(Component.literal("HUD Editor"));
        this.switched = switched;
        this.manager = manager;
        this.returnTo = returnTo;
        overlay = new HudChatOverlay(manager, accent);
        if (hudPanel == null) hudPanel = new ClickGuiScreen(manager, null, accent, new Category[] {Category.HUD}, true);
    }

    public Screen returnTo() {
        return returnTo;
    }

    @Override
    protected void init() {
        overlay.init(width, height);
        hudPanel.init(width, height);
        ClickGuiScreen.fitBehind(ClickGuiScreen.behind(returnTo), width, height);
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        overlay.resize(width, height);
        hudPanel.resize(width, height);
        ClickGuiScreen.fitBehind(ClickGuiScreen.behind(returnTo), width, height);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        if (!ClickGuiScreen.extractBehind(graphics, ClickGuiScreen.behind(returnTo)) && minecraft.level == null) {
            extractPanorama(graphics);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        boolean overPanel = panelDragging || hudPanel.contains(mouseX, mouseY);
        if (overPanel) graphics.extractWithoutMouse(() -> overlay.extractRenderState(graphics));
        else overlay.extractRenderState(graphics);
        graphics.nextStratum();
        hudPanel.extractRenderState(graphics);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (hudPanel.closing()) return true;
        if (hudPanel.contains(event.x(), event.y()) || hudPanel.isTyping()) {
            panelDragging = true;
            return hudPanel.mouseClicked(event, doubleClick);
        }
        return overlay.mouseClicked(event, doubleClick) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (hudPanel.closing()) return true;
        if (panelDragging) return hudPanel.mouseDragged(event, deltaX, deltaY);
        return overlay.mouseDragged(event, deltaX, deltaY) || super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (panelDragging) {
            panelDragging = false;
            return hudPanel.mouseReleased(event);
        }
        return overlay.mouseReleased(event) || super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (hudPanel.closing()) return true;
        if (hudPanel.contains(mouseX, mouseY)) return hudPanel.mouseScrolled(mouseX, mouseY, horizontal, vertical);
        return overlay.mouseScrolled(mouseX, mouseY, horizontal, vertical)
                || super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (hudPanel.closing()) return true;
        boolean escape = event.key() == InputConstants.KEY_ESCAPE;
        if ((!escape || hudPanel.isTyping()) && hudPanel.keyPressed(event)) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        return hudPanel.keyReleased(event) || super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return hudPanel.charTyped(event) || super.charTyped(event);
    }

    @Override
    public void tick() {
        super.tick();
        hudPanel.tick();
    }

    @Override
    public void removed() {
        overlay.removed();
        hudPanel.removed();
        if (!returning && returnTo != null) returnTo.removed();
        super.removed();
    }

    @Override
    public void onClose() {
        if (switched) leave(() -> manager.get(ClickGuiModule.class).returnFromHudEditor());
        else exit();
    }

    public void exit() {
        leave(() -> minecraft.gui.setScreen(returnTo));
    }

    private void leave(Runnable action) {
        hudPanel.closeThen(() -> {
            returning = true;
            action.run();
        });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
