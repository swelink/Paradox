package cc.swelink.systems.modules.render;

import cc.swelink.Paradox;
import cc.swelink.renderer.UiTokens;
import cc.swelink.settings.ModeSetting;
import cc.swelink.utils.combat.Targets;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.gui.screens.ClickGuiStyle;
import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.DigitAnimation;
import cc.swelink.renderer.Glass;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.SpringAnimation;
import cc.swelink.renderer.SquarePanel;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.SecondsSetting;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.hud.HudPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Locale;

public final class TargetHudModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final Identifier HEART = Paradox.id("icons/hud/heart.png");
    private static final int TRACK = 0xFF252529;
    private static final float HEAD_RADIUS = 8;
    private static final float HEALTH_SIZE = UiTokens.TEXT_MICRO;
    private static final float HEART_SIZE = 9;
    private static final float HEART_GAP = 1.5f;
    private static final float DAMAGE_DURATION = 0.35f;
    private static final float TRAIL_HOLD = 0.3f;
    private static final int DAMAGE_COLOR = 0xFFFF5252;
    private static final float ITEM_GAP = 2;
    private static final Layout DEFAULT_LAYOUT = new Layout(140, 52, 42, 52, UiTokens.PANEL_PADDING, UiTokens.TEXT_EMPHASIS,
            4, 12, 20, 35, 11, 6);
    private static final Layout SQUARE_LAYOUT = new Layout(120, 32, 26, 32, 0, UiTokens.TEXT_MICRO,
            3.6f, 10, 17.75f, 15.5f, 1, 3);
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND
    };
    private final ModeSetting style = addSetting(SquarePanel.setting());
    private final SecondsSetting holdTime = addSetting(new SecondsSetting("Hold time", 10, 50));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private AbstractClientPlayer heldTarget;
    private long lastSeen;
    private final HudPlacement placement = new HudPlacement(0.5f, -1, true, 40);
    private final SpringAnimation visibilityMotion = new SpringAnimation();
    private final SpringAnimation healthMotion = new SpringAnimation();
    private final DigitAnimation healthDigits = new DigitAnimation(HEALTH_SIZE);
    private final SpringAnimation damageTrailMotion = new SpringAnimation();
    private AbstractClientPlayer healthTarget;
    private float previousHealth;
    private int previousHurtTime;
    private float damageAge = DAMAGE_DURATION;
    private float trailHold;
    private boolean trailReleasing;
    private final FrameClock visibilityClock = new FrameClock();
    private float visibility;
    private final SpringAnimation widthMotion = new SpringAnimation();
    private boolean visible;
    private AbstractClientPlayer exitingTarget;

    public TargetHudModule() {
        super("TargetHUD", "Shows your target's health", Category.RENDER);
    }

    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if (client.player == null || client.level == null || client.gui.hud.isHidden()) {
            resetHeldTarget();
            clearVisibility();
            return;
        }
        boolean chat = HudPlacement.canDrag(client);
        AbstractClientPlayer selected = isEnabled() ? getTarget(client, chat) : null;
        float delta = visibilityClock.nextDelta();
        visibility = Math.clamp(visibilityMotion.update(selected == null ? 0 : 1, HudPopAnimation.speed(animation), 0.85f,
                delta), 0, 1);
        if (selected != null) exitingTarget = selected;
        AbstractClientPlayer player = exitingTarget;
        if (player == null || player.level() != client.level || selected == null && visibility <= 0.001f) {
            clearVisibility();
            return;
        }
        visible = selected != null;
        if (!chat || !visible) stopDragging();
        float actualHealth = healthFraction(player);
        float totalHealth = player.getHealth() + player.getAbsorptionAmount();
        if (healthTarget != player) {
            healthTarget = player;
            healthMotion.reset(actualHealth);
            damageTrailMotion.reset(actualHealth);
            damageAge = DAMAGE_DURATION;
            trailHold = 0;
            trailReleasing = false;
        } else {
            damageAge = Math.min(DAMAGE_DURATION, damageAge + delta);
            trailHold = Math.max(0, trailHold - delta);
            if (totalHealth < previousHealth - 0.001f || player.hurtTime > previousHurtTime) {
                damageAge = 0;
                if (!trailReleasing && trailHold <= 0) {
                    trailHold = TRAIL_HOLD;
                    damageTrailMotion.reset(damageTrailMotion.value());
                }
            }
        }
        previousHealth = totalHealth;
        previousHurtTime = player.hurtTime;
        float health = Math.clamp(healthMotion.update(actualHealth, 14, 1, delta), 0, 1);
        float trail = trailHold > 0 ? damageTrailMotion.value() : damageTrailMotion.update(actualHealth, 5, 1, delta);
        if (damageTrailMotion.value() < health) damageTrailMotion.reset(health);
        trailReleasing = trailHold <= 0 && damageTrailMotion.value() > health + 0.002f;
        float trailingHealth = Math.max(health, Math.clamp(trail, 0, 1));
        float scale = placement.renderScale(client);
        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        try (var renderer = new Renderer2D(graphics)) {
            String name = player.getName().getString();
            float targetWidth = Math.max(layout().minWidth(), renderer.text.measure(name, layout().nameSize()).width()
                    + layout().headPanel() + layout().padding() + Math.max(layout().padding(), layout().barInset()));
            if (widthMotion.value() == 0) widthMotion.reset(targetWidth);
            float width = widthMotion.update(targetWidth, 26, 1, delta);
            float height = layout().height() + titleHeight();
            placement.update(client, width, height);
            int edges = placement.touchedEdges();
            HudPopAnimation.reveal(renderer, animation, visibility, placement.x(), placement.y(), width, height, edges);
            graphics.pose().translate(placement.x(), placement.y());
            drawHud(renderer, player, width, health, trailingHealth, damageAge, edges, healthDigits, delta);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private void clearVisibility() {
        visibility = 0;
        visibilityMotion.reset(0);
        visibilityClock.reset();
        exitingTarget = null;
        healthTarget = null;
        healthMotion.reset(0);
        damageTrailMotion.reset(0);
        previousHealth = 0;
        previousHurtTime = 0;
        damageAge = DAMAGE_DURATION;
        trailHold = 0;
        trailReleasing = false;
        widthMotion.reset(0);
        placement.clearSize();
        visible = false;
        stopDragging();
    }

    private AbstractClientPlayer getTarget(Minecraft client, boolean chat) {
        if (chat) {
            resetHeldTarget();
            return client.player;
        }
        AbstractClientPlayer selected = null;
        if (Paradox.TARGETS.current() instanceof AbstractClientPlayer reported && reported != client.player
                && reported.isAlive() && !reported.isSpectator() && !Targets.bot(reported)) {
            selected = reported;
        } else if (client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof AbstractClientPlayer player && player != client.player
                && player.isAlive() && !player.isSpectator() && !Targets.bot(player)) {
            selected = player;
        }
        return holdTarget(selected, holdTime.seconds(), System.nanoTime());
    }

    private static float healthFraction(AbstractClientPlayer player) {
        return Math.clamp(player.getHealth() / Math.max(1, player.getMaxHealth()), 0, 1);
    }

    private void drawHud(Renderer2D renderer, AbstractClientPlayer player, float width, float health,
                         float trailingHealth, float damageAge, int edges, DigitAnimation healthDigits, float delta) {
        String name = player.getName().getString();
        var layout = layout();
        float headSize = layout.headSize();
        float barHeight = layout.barHeight();
        drawBackground(renderer, width, edges);
        renderer.graphics().pose().translate(0, titleHeight());
        float hurt = 1 - FrameClock.smoothStep(Math.clamp(damageAge / DAMAGE_DURATION, 0, 1));
        float shake = 1 - Math.clamp(damageAge / 0.24f, 0, 1);
        float headOffset = (float) Math.sin(damageAge * 75) * 1.5f * shake * shake;
        float headOffsetY = (float) Math.sin(damageAge * 95) * 0.8f * shake * shake;
        int headColor = ARGB.srgbLerp(hurt, 0xFFFFFFFF, 0xFFFF7070);
        var skin = player.getSkin().body().texturePath();
        float headX = (layout.headPanel() - headSize) / 2;
        float headY = (layout.height() - headSize) / 2;
        float headRadius = square() ? 0 : HEAD_RADIUS;
        renderer.textures.roundedRegion(skin, headX + headOffset, headY + headOffsetY, headSize, headSize, headRadius,
                8f / 64, 8f / 64, 16f / 64, 16f / 64, headColor);
        renderer.textures.roundedRegion(skin, headX + headOffset, headY + headOffsetY, headSize, headSize, headRadius,
                40f / 64, 8f / 64, 48f / 64, 16f / 64, headColor);
        float contentX = layout.headPanel() + layout.padding();
        float contentWidth = width - contentX - Math.max(layout.padding(), layout.barInset());
        float nameHeight = renderer.text.lineHeight(layout.nameSize());
        float nameY = layout.nameY();
        int displayedHealth = Math.max(player.isAlive() ? 1 : 0, Math.round(health * player.getMaxHealth()));
        healthDigits.update(renderer, Integer.toString(displayedHealth), delta);
        try (var clip = renderer.clips.push(contentX, nameY - 1, contentWidth, nameHeight + 2)) {
            renderer.text.draw(name, contentX, nameY, layout.nameSize(), ThemeColors.text());
        }
        float barX = contentX;
        float barY = layout.barY();
        float barWidth = width - barX - layout.barInset();
        float barRadius = square() ? 0 : barHeight / 2;
        if (health < 1) {
            renderer.sdf.roundedRect(barX, barY, barWidth, barHeight, barRadius, TRACK);
        }
        float filled = barWidth * health;
        float trailingFilled = barWidth * trailingHealth;
        if (trailingFilled > filled + 0.1f) {
            renderer.sdf.clippedRoundedRect(barX, barY, barWidth, barHeight, barRadius, DAMAGE_COLOR,
                    barX + filled, barY - 1, barX + trailingFilled + (trailingHealth >= 1 ? 1 : 0),
                    barY + barHeight + 1);
        }
        if (filled > 0) {
            renderer.sdf.waveRect(barX, barY, barWidth, barHeight, barRadius, colors.waveStart(), colors.waveEnd(),
                    ThemeColors.wavePhase(), barX - 1, barX + filled + (health >= 1 ? 1 : 0));
        }
        if (square()) {
            float healthY = barY + barHeight;
            renderer.text.draw(Integer.toString(displayedHealth), barX, renderer.text.topInBox(healthY,
                    layout.height() - layout.barInset() - healthY, HEALTH_SIZE), HEALTH_SIZE, ThemeColors.text());
        } else {
            float healthX = barX + (barWidth - healthDigits.width() - HEART_GAP - HEART_SIZE) / 2;
            healthDigits.draw(renderer, healthX,
                    renderer.text.topInBox(barY, barHeight, HEALTH_SIZE), (glyphX, glyphY) -> ThemeColors.text());
            renderer.textures.icon(HEART, healthX + healthDigits.width() + HEART_GAP,
                    barY + (barHeight - HEART_SIZE) / 2, HEART_SIZE, ThemeColors.text());
        }
        float itemsWidth = SLOTS.length * (layout.itemSize() + ITEM_GAP) - ITEM_GAP;
        float itemX = square() ? barX + barWidth - itemsWidth : contentX;
        drawEquipment(renderer, player, itemX, layout.itemY(), layout.itemSize());
    }

    private void drawBackground(Renderer2D renderer, float width, int edges) {
        float height = layout().height() + titleHeight();
        if (square()) {
            SquarePanel.draw(renderer, name(), 0, 0, width, height, edges, shadow.get());
            return;
        }
        float radius = cornerRadius();
        if (shadow.get()) BlurRenderer.shadow(renderer, 0, 0, width, height, radius);
        renderer.blur.frostedGlass(renderer, Glass.HUD, 0, 0, width, height, radius, ThemeColors.hudPanel(),
                layout().headPanel(), ClickGuiStyle.bodyFill(), edges);
    }

    private boolean square() {
        return SquarePanel.active(style);
    }

    private Layout layout() {
        return square() ? SQUARE_LAYOUT : DEFAULT_LAYOUT;
    }

    private float titleHeight() {
        return square() ? SquarePanel.TITLE_HEIGHT : 0;
    }

    private static void drawEquipment(Renderer2D renderer, AbstractClientPlayer player, float x, float y,
                                      float size) {
        renderer.graphics().nextStratum();
        for (int i = 0; i < SLOTS.length; i++) {
            var stack = player.getItemBySlot(SLOTS[i]);
            if (stack.isEmpty()) continue;
            renderer.item(player, stack, x + i * (size + ITEM_GAP), y, size, i);
        }
    }

    public static String healthText(float health) {
        float displayed = Math.round(health * 10) / 10f;
        return displayed == Math.round(displayed)
                ? Integer.toString(Math.round(displayed)) : String.format(Locale.ROOT, "%.1f", displayed);
    }

    @Override
    public float cornerRadius() {
        return square() ? 0 : UiTokens.RADIUS_HUD;
    }

    @Override
    public HudPlacement placement() {
        return placement;
    }

    @Override
    public boolean visibleForDragging() {
        return visible;
    }

    @Override
    protected void onEnable() {
        resetHeldTarget();
    }

    @Override
    protected void onDisable() {
        resetHeldTarget();
        stopDragging();
    }
    private AbstractClientPlayer holdTarget(AbstractClientPlayer selected, double seconds, long now) {
        if (selected != null) {
            heldTarget = selected;
            lastSeen = now;
        }
        if (heldTarget == null || !heldTarget.isAlive() || heldTarget.isSpectator() || heldTarget.isRemoved()
                || now - lastSeen > seconds * 1_000_000_000L) {
            heldTarget = null;
        }
        return heldTarget;
    }

    private void resetHeldTarget() {
        heldTarget = null;
        lastSeen = 0;
    }

    private record Layout(float minWidth, float height, float headSize, float headPanel, float padding, float nameSize,
                          float nameY, float itemSize, float itemY,
                          float barY, float barHeight, float barInset) {
    }
}
