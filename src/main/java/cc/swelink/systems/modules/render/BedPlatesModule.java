package cc.swelink.systems.modules.render;

import cc.swelink.events.EventHandler;
import cc.swelink.events.OverlayRenderEvent;
import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.DistanceScale;
import cc.swelink.renderer.Glass;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.UiTokens;
import cc.swelink.settings.BooleanSetting;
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

    private static final float HEIGHT = UiTokens.PANEL_HEADER_HEIGHT;
    private static final float PADDING = UiTokens.PANEL_PADDING;
    private static final float RADIUS = UiTokens.RADIUS_HUD;
    private static final float FONT_SIZE = UiTokens.TEXT_TITLE;
    private static final float ITEM_SIZE = 16;
    private static final float ITEM_INSET = (HEIGHT - ITEM_SIZE) / 2;
    private static final float TEXT_GAP = 6;
    private static final float MIN_SCALE = 0.8f;
    private static final double LIFT = 0.3;
    private static final int MAX_LAYERS = 5;
    private static final int LAYER_SHARE = 3;
    private static final int REFRESH_TICKS = 5;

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
        float width = ITEM_INSET;
        for (var cover : plate.blocks()) width += coverWidth(renderer, cover);
        var pose = renderer.graphics().pose();
        pose.pushMatrix();
        try {
            pose.translate(centerX, bottomY);
            pose.scale(scale);
            pose.translate(-width / 2, -HEIGHT);
            BlurRenderer.endGroup(renderer);
            if (shadow.get()) BlurRenderer.shadow(renderer, 0, 0, width, HEIGHT, RADIUS);
            renderer.blur.frostedGlass(renderer, Glass.HUD, 0, 0, width, HEIGHT, RADIUS, ThemeColors.hudPanel());
            drawCounts(renderer, plate);
            renderer.graphics().nextStratum();
            drawItems(renderer, plate);
        } finally {
            pose.popMatrix();
        }
    }

    private static void drawCounts(Renderer2D renderer, Plate plate) {
        float x = ITEM_INSET;
        for (var cover : plate.blocks()) {
            renderer.text.draw(cover.count(), x + ITEM_SIZE + TEXT_GAP, renderer.text.topInBox(0, HEIGHT, FONT_SIZE), FONT_SIZE,
                    ThemeColors.text());
            x += coverWidth(renderer, cover);
        }
    }

    private static void drawItems(Renderer2D renderer, Plate plate) {
        var graphics = renderer.graphics();
        float x = ITEM_INSET;
        for (var cover : plate.blocks()) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(x, ITEM_INSET);
            graphics.fakeItem(cover.stack(), 0, 0);
            graphics.pose().popMatrix();
            x += coverWidth(renderer, cover);
        }
    }

    private static float coverWidth(Renderer2D renderer, Cover cover) {
        return ITEM_SIZE + TEXT_GAP + renderer.text.measure(cover.count(), FONT_SIZE).width() + PADDING;
    }

    private record Layer(int size, List<Item> items) {
    }

    private record Cover(ItemStack stack, String count) {
    }

    private record Plate(Vec3 anchor, List<Cover> blocks) {
    }
}
