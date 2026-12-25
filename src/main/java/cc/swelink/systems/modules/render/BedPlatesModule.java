package cc.swelink.systems.modules.render;

import cc.swelink.events.EventHandler;
import cc.swelink.events.OverlayRenderEvent;
import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.DistanceScale;
import cc.swelink.renderer.Glass;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SquarePanel;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.UiTokens;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.hud.HudPlacement;
import cc.swelink.utils.world.BedScanner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

public final class BedPlatesModule extends Module {
    private final boolean Bypass = true;

    private static final float RADIUS = UiTokens.RADIUS_HUD;
    private static final float ITEM_SIZE = 16;
    private static final Layout DEFAULT_LAYOUT = new Layout(0, UiTokens.PANEL_HEADER_HEIGHT, UiTokens.PANEL_PADDING,
            UiTokens.TEXT_TITLE, 6);
    private static final Layout SQUARE_LAYOUT = new Layout(SquarePanel.TITLE_HEIGHT, 22, 5, SquarePanel.TEXT_SIZE, 4);
    private static final float MIN_SCALE = 0.8f;
    private static final double LIFT = 0.3;
    private static final int MAX_LAYERS = 5;
    private static final int LAYER_SHARE = 3;
    private static final int REFRESH_TICKS = 5;

    private final ModeSetting style = addSetting(SquarePanel.setting());
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));

    private final BedScanner scanner = new BedScanner();
    private List<Plate> plates = List.of();
    private int ticks;

    public BedPlatesModule() {
        super("BedPlates", "Shows the blocks covering beds", Category.RENDER);
    }

    @Override
    protected void onDisable() {
        scanner.clear();
        plates = List.of();
    }

    @Override
    public void tick(Minecraft client) {
        scanner.tick(client);
        if (ticks++ % REFRESH_TICKS != 0) return;
        var found = new ArrayList<Plate>();
        for (var bed : scanner.beds()) {
            var plate = plate(client.level, bed);
            if (!plate.blocks().isEmpty()) found.add(plate);
        }
        plates = found;
    }

    @EventHandler(priority = 25)
    private void onOverlayRender(OverlayRenderEvent event) {
        render(event.client(), event.graphics());
    }

    private static Plate plate(ClientLevel level, BedScanner.Bed bed) {
        var blocks = new LinkedHashMap<Item, Integer>();
        int layers = 0;
        for (var layer : layers(level, bed)) {
            if (layer.items().isEmpty() || layers > 0 && layer.items().size() * LAYER_SHARE < layer.size()) break;
            for (var item : layer.items()) blocks.merge(item, 1, Integer::sum);
            layers++;
        }
        var center = bed.bounds().getCenter();
        var anchor = new Vec3(center.x, bed.foot().getY() + 1 + layers + LIFT, center.z);
        return new Plate(anchor, blocks.entrySet().stream()
                .map(entry -> new Cover(new ItemStack(entry.getKey()), Integer.toString(entry.getValue()))).toList());
    }

    private static List<Layer> layers(ClientLevel level, BedScanner.Bed bed) {
        var sizes = new int[MAX_LAYERS];
        var items = new ArrayList<List<Item>>();
        for (int i = 0; i < MAX_LAYERS; i++) items.add(new ArrayList<>());
        var foot = bed.foot();
        int reach = MAX_LAYERS + 1;
        for (var pos : BlockPos.betweenClosed(foot.offset(-reach, 0, -reach), foot.offset(reach, MAX_LAYERS, reach))) {
            int distance = Math.min(pos.distManhattan(foot), pos.distManhattan(bed.head()));
            if (distance == 0 || distance > MAX_LAYERS) continue;
            sizes[distance - 1]++;
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof BedBlock) continue;
            var item = state.getBlock().asItem();
            if (!state.canBeReplaced() && item != Items.AIR) items.get(distance - 1).add(item);
        }
        var layers = new ArrayList<Layer>();
        for (int i = 0; i < MAX_LAYERS; i++) layers.add(new Layer(sizes[i], items.get(i)));
        return layers;
    }

    private void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if (client.player == null || client.level == null || client.gui.hud.isHidden() || plates.isEmpty()) return;
        var camera = client.gameRenderer.mainCamera();
        var matrix = camera.getViewRotationProjectionMatrix(new Matrix4f());
        float scale = HudPlacement.scale(client);
        float width = graphics.guiWidth() / scale;
        float height = graphics.guiHeight() / scale;
        var ordered = new ArrayList<>(plates);
        ordered.sort(Comparator.comparingDouble((Plate plate) -> plate.anchor().distanceToSqr(camera.position())).reversed());
        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        try (var renderer = new Renderer2D(graphics, TextRenderer.Font.MEDIUM)) {
            for (var plate : ordered) {
                var point = plate.anchor().subtract(camera.position());
                var projected = matrix.transform(new Vector4f((float) point.x, (float) point.y, (float) point.z, 1));
                if (!projected.isFinite() || projected.w <= 0.001f) continue;
                float x = (projected.x / projected.w + 1) * width / 2;
                float y = (1 - projected.y / projected.w) * height / 2;
                if (x < 0 || x > width || y < 0 || y > height) continue;
                draw(renderer, plate, x, y, Math.max(MIN_SCALE, DistanceScale.atDepth(DistanceScale.depth(projected.w, matrix))));
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private void draw(Renderer2D renderer, Plate plate, float centerX, float bottomY, float scale) {
        var layout = layout();
        float width = layout.itemInset();
        for (var cover : plate.blocks()) width += layout.coverWidth(renderer, cover);
        if (square()) width = Math.max(width, SquarePanel.titleWidth(renderer, name()));
        float height = layout.titleHeight() + layout.bodyHeight();
        var pose = renderer.graphics().pose();
        pose.pushMatrix();
        try {
            pose.translate(centerX, bottomY);
            pose.scale(scale);
            pose.translate(-width / 2, -height);
            BlurRenderer.endGroup(renderer);
            drawBackground(renderer, width, height);
            pose.translate(0, layout.titleHeight());
            drawCounts(renderer, layout, plate);
            renderer.graphics().nextStratum();
            drawItems(renderer, layout, plate);
        } finally {
            pose.popMatrix();
        }
    }

    private void drawBackground(Renderer2D renderer, float width, float height) {
        if (square()) {
            SquarePanel.draw(renderer, name(), 0, 0, width, height, 0, shadow.get());
            return;
        }
        if (shadow.get()) BlurRenderer.shadow(renderer, 0, 0, width, height, RADIUS);
        renderer.blur.frostedGlass(renderer, Glass.HUD, 0, 0, width, height, RADIUS, ThemeColors.hudPanel());
    }

    private static void drawCounts(Renderer2D renderer, Layout layout, Plate plate) {
        float x = layout.itemInset();
        float y = renderer.text.topInBox(0, layout.bodyHeight(), layout.fontSize());
        for (var cover : plate.blocks()) {
            renderer.text.draw(cover.count(), x + ITEM_SIZE + layout.textGap(), y, layout.fontSize(), ThemeColors.text());
            x += layout.coverWidth(renderer, cover);
        }
    }

    private static void drawItems(Renderer2D renderer, Layout layout, Plate plate) {
        var graphics = renderer.graphics();
        float x = layout.itemInset();
        for (var cover : plate.blocks()) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(x, layout.itemInset());
            graphics.fakeItem(cover.stack(), 0, 0);
            graphics.pose().popMatrix();
            x += layout.coverWidth(renderer, cover);
        }
    }

    private boolean square() {
        return SquarePanel.active(style);
    }

    private Layout layout() {
        return square() ? SQUARE_LAYOUT : DEFAULT_LAYOUT;
    }

    private record Layout(float titleHeight, float bodyHeight, float padding, float fontSize, float textGap) {
        private float itemInset() {
            return (bodyHeight - ITEM_SIZE) / 2;
        }

        private float coverWidth(Renderer2D renderer, Cover cover) {
            return ITEM_SIZE + textGap + renderer.text.measure(cover.count(), fontSize).width() + padding;
        }
    }

    private record Layer(int size, List<Item> items) {
    }

    private record Cover(ItemStack stack, String count) {
    }

    private record Plate(Vec3 anchor, List<Cover> blocks) {
    }
}
