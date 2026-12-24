package cc.swelink.systems.modules.render;

import cc.swelink.renderer.UiTokens;
import cc.swelink.Paradox;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SpringAnimation;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.SdfPipeline;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.client.ClickGuiModule;
import cc.swelink.utils.hud.HudPlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ModuleListModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final Set<String> HIDDEN_MODES = Set.of("Rotation", "Movefix mode");
    private static final float FONT_SIZE = UiTokens.TEXT_CAPTION;
    private static final float BOX_HEIGHT = 15;
    private static final float GAP = 0;
    private static final float ROW_HEIGHT = BOX_HEIGHT + GAP;
    private static final float PADDING = 3;
    private static final String DEFAULT = "Default";
    private static final String ROUNDED = "Rounded";
    private static final float ROUNDED_RADIUS = 5;
    private static final float BAR_WIDTH = 1;
    private static final float BAR_SLICE = 3;
    private static final float BORDER_WIDTH = 1;
    private static final float SLIDE_TIME = 0.1f;
    private static final float RELEASE = 0.3f;
    private static final float MAX_BRIDGE = 3;
    private static final Set<String> EMPTY_CHOICES = Set.of("off", "none", "disabled");
    private final ModeSetting style = addSetting(new ModeSetting("Style", DEFAULT, DEFAULT, ROUNDED));
    private final BooleanSetting modes = addSetting(new BooleanSetting("Show mode", true));
    private final BooleanSetting background = addSetting(new BooleanSetting("Background", true));
    private final BooleanSetting accentBar = addSetting(new BooleanSetting("Accent bar", true));
    private final BooleanSetting border = addSetting(new BooleanSetting("Border", false));
    private final AccentSettings colors = new AccentSettings(this::addSetting, true);
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(1, 0, false);
    private final FrameClock clock = new FrameClock();
    private final HudPopAnimation pop = new HudPopAnimation(animation);
    private static final String[] PLACEHOLDERS = {"Lorem", "Ipsum"};
    private final Map<Object, Entry> entries = new IdentityHashMap<>();

    public ModuleListModule() {
        super("ModuleList", "Lists enabled modules", Category.RENDER);
        shadow.visibleWhen(background::get);
    }

    @Override
    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if (client.player == null || client.level == null || client.gui.hud.isHidden()
                || !isEnabled() && !pop.exiting()) {
            clear();
            return;
        }
        if (!HudPlacement.canDrag(client) || !isEnabled()) stopDragging();
        boolean dragging = placement.isDragging();
        float delta = clock.nextDelta();
        entries.keySet().removeIf(key -> key instanceof Module module && !listed(module));
        boolean preview = false;
        if (isEnabled()) {
            boolean settled = entries.entrySet().stream().anyMatch(item -> item.getKey() instanceof Module
                    && !item.getValue().leaving && item.getValue().space() > 0.5f);
            for (var module : Paradox.MODULES.modules()) {
                if (module.isEnabled() && listed(module)) {
                    entries.computeIfAbsent(module, ignored -> {
                        var created = entry();
                        if (!settled) created.space.reset(1);
                        return created;
                    });
                }
            }
            preview = HudPlacement.canDrag(client) && Paradox.MODULES.modules().stream()
                    .noneMatch(module -> module.isEnabled() && listed(module));
            if (!preview && Paradox.MODULES.modules().stream().anyMatch(module -> module.isEnabled() && listed(module))) {
                entries.keySet().removeIf(key -> key instanceof String);
            }
            if (preview) {
                for (var placeholder : PLACEHOLDERS) entries.computeIfAbsent(placeholder, ignored -> entry());
            }
        }
        for (var item : entries.entrySet()) {
            float target = shown(item.getKey(), preview) ? 1 : 0;
            var entry = item.getValue();
            entry.leaving = target == 0;
            if (dragging) entry.visibility.reset(target);
            else if (target == 0 || entry.space() >= 1 || entry.visibility.value() > 0) {
                linear(entry.visibility, target, 1 / SLIDE_TIME, delta);
            }
        }
        boolean showing = preview;
        entries.entrySet().removeIf(item -> !shown(item.getKey(), showing) && item.getValue().visibility.value() == 0
                && item.getValue().space() == 0);
        if (entries.isEmpty()) {
            clear();
            return;
        }
        var pose = graphics.pose();
        pose.pushMatrix();
        float scale = placement.renderScale(client);
        pose.scale(scale);
        try (var renderer = new Renderer2D(graphics, TextRenderer.Font.MEDIUM)) {
            boolean left = placement.alignLeft();
            var rows = new ArrayList<Row>();
            float width = 0;
            float height = 0;
            for (var item : entries.entrySet()) {
                String name = item.getKey() instanceof Module module ? module.name() : (String) item.getKey();
                String suffix = item.getKey() instanceof Module module ? suffix(module, left) : "";
                float nameWidth = renderer.text.measure(name, FONT_SIZE).width();
                float suffixWidth = renderer.text.measure(suffix, FONT_SIZE).width();
                float textWidth = nameWidth + suffixWidth;
                float rowWidth = (float) Math.ceil((textWidth + PADDING * 2 + barWidth()) / BORDER_WIDTH) * BORDER_WIDTH;
                width = Math.max(width, rowWidth);
                var spacing = item.getValue();
                float spaceTarget = spacing.leaving && spacing.visibility.value() == 0 ? 0 : 1;
                if (dragging) spacing.space.reset(spaceTarget);
                else linear(spacing.space, spaceTarget, 1 / SLIDE_TIME, delta);
                height += ROW_HEIGHT * spacing.space();
                rows.add(new Row(name, suffix, nameWidth, suffixWidth, rowWidth, item.getValue()));
            }
            height = Math.max(BOX_HEIGHT, height - GAP);
            Comparator<Row> order = Comparator.comparingDouble(Row::width).reversed().thenComparing(Row::name);
            rows.sort(order);
            if (placement.lowerHalf()) Collections.reverse(rows);
            placement.updateAnchored(client, width, height, BOX_HEIGHT);
            pop.apply(renderer, placement.x(), placement.y(), width, height, placement.touchedEdges());
            float pixel = 1f / Math.max(Math.abs(pose.m11()) * client.getWindow().getGuiScale(), 0.0001f);
            float seam = pop.value() < 0.999f ? pixel : 0;
            left = placement.alignLeft();
            float originX = placement.x();
            float originY = placement.y();
            float textOffsetX = PADDING + (left ? barWidth() : 0);
            float textOffsetY = (BOX_HEIGHT - renderer.text.lineHeight(FONT_SIZE)) / 2;
            float offset = 0;
            var visibleRows = new ArrayList<VisibleRow>();
            var releasedRows = new ArrayList<VisibleRow>();
            for (var row : rows) {
                float amount = row.entry().visibility.value();
                float restingX = left ? originX : originX + width - row.width();
                float slide = (1 - amount) * row.width();
                var entry = row.entry();
                float targetY = originY + offset;
                entry.y.reset(targetY);
                entry.placed = true;
                boolean occupies = entry.occupies();
                float rowY = entry.y.value();
                float top = snap(rowY, pixel);
                float bottom = snap(rowY + BOX_HEIGHT, pixel);
                float restingLeft = snap(restingX, pixel);
                float restingRight = snap(restingX + row.width(), pixel);
                float rowLeft = snap(restingLeft + (left ? -slide : slide), pixel);
                float rowRight = rowLeft + restingRight - restingLeft;
                var visible = new VisibleRow(row, rowLeft, top, rowRight, bottom, restingLeft, restingRight, Math.clamp(amount, 0, 1));
                if (occupies) visibleRows.add(visible);
                else releasedRows.add(visible);
                offset += ROW_HEIGHT * entry.space();
            }
            int count = visibleRows.size();
            int total = count + releasedRows.size();
            int touched = border.get() ? 0 : placement.touchedEdges();
            float outerLeft = Float.MAX_VALUE;
            float outerRight = -Float.MAX_VALUE;
            for (var visible : visibleRows) {
                outerLeft = Math.min(outerLeft, visible.restingLeft());
                outerRight = Math.max(outerRight, visible.restingRight());
            }
            var slots = new ArrayList<RowShapes.Slot>();
            for (var visible : visibleRows) {
                slots.add(new RowShapes.Slot(visible.top(), visible.bottom(), visible.shownLeft(), visible.shownRight(),
                        Math.clamp((visible.amount() - RELEASE) / (1 - RELEASE), 0, 1),
                        (touched & BlurRenderer.LEFT) != 0 && Math.abs(visible.restingLeft() - outerLeft) < 0.5f,
                        (touched & BlurRenderer.RIGHT) != 0 && Math.abs(visible.restingRight() - outerRight) < 0.5f));
            }
            boolean atTop = (touched & BlurRenderer.TOP) != 0;
            boolean atBottom = (touched & BlurRenderer.BOTTOM) != 0;
            float screenTop = atTop ? originY : Float.NaN;
            float screenBottom = atBottom ? originY + height : Float.NaN;
            float radius = style.get().equals(ROUNDED) ? SdfPipeline.corner(ROUNDED_RADIUS) : 0;
            var corners = new float[total][];
            var fillets = new float[total][];
            var vertical = new int[total];
            for (int i = 0; i < total; i++) {
                corners[i] = new float[] {radius, radius, radius, radius};
                fillets[i] = new float[4];
            }
            for (int i = 0; i < count; i++) {
                var visible = visibleRows.get(i);
                var slot = slots.get(i);
                float[] shape = RowShapes.corners(slots, i, radius, screenTop, screenBottom);
                for (int corner = 0; corner < 4; corner++) {
                    boolean docked = corner == 0 || corner == 3 ? slot.dockLeft() : slot.dockRight();
                    corners[i][corner] = Math.max(shape[corner], 0);
                    fillets[i][corner] = Math.max(-shape[corner], 0);
                    if (docked && shape[corner] < 0) vertical[i] |= 1 << corner;
                }
            }
            if (showsBar()) {
                for (int i = 0; i < total; i++) squareBarSide(corners[i], fillets[i], left);
            }
            for (var released : releasedRows) {
                visibleRows.add(released);
            }
            int primary = colors.textPrimary();
            int secondary = colors.textSecondary();
            float phase = ThemeColors.wavePhase();
            var drawOrder = new ArrayList<Integer>(total);
            for (int i = count; i < total; i++) drawOrder.add(i);
            for (int i = 0; i < count; i++) if (visibleRows.get(i).amount() < 0.999f) drawOrder.add(i);
            for (int i = 0; i < count; i++) if (visibleRows.get(i).amount() >= 0.999f) drawOrder.add(i);
            if (background.get() && shadow.get()) {
                var shadows = new ArrayList<SdfPipeline.ShadowBox>(total);
                for (var visible : visibleRows) {
                    shadows.add(new SdfPipeline.ShadowBox(visible.shownLeft(), visible.top(), visible.shownRight() - visible.shownLeft(),
                            visible.bottom() - visible.top(), visible.amount()));
                }
                BlurRenderer.group(renderer);
                renderer.sdf.shadows(shadows);
            }
            for (int i : drawOrder) {
                var visible = visibleRows.get(i);
                float overlap = i > 0 && i < count ? overlap(visibleRows.get(i - 1), visible, seam) : 0;
                var row = visible.row();
                float clipLeft = left ? visible.restingLeft() : visible.restingLeft() - radius;
                float clipRight = left ? visible.restingRight() + radius : visible.restingRight();
                try (var fade = renderer.pushOpacity(FrameClock.smoothStep(Math.clamp(visible.amount() * 1.6f, 0, 1)))) {
                    if (background.get()) {
                        renderer.blur.frostedGlassShape(renderer, visible.shownLeft(), visible.top() - overlap,
                                visible.shownRight() - visible.shownLeft(), visible.bottom() - visible.top() + overlap,
                                ThemeColors.hudPanel(), corners[i], fillets[i], vertical[i]);
                    }
                }
                try (var clip = visible.amount() < 1 ? renderer.clips.push(clipLeft, visible.top() - radius,
                        clipRight - clipLeft, BOX_HEIGHT + radius * 2) : null;
                     var fade = renderer.pushOpacity(FrameClock.smoothStep(Math.clamp(visible.amount() * 1.6f, 0, 1)))) {
                    if (showsBar()) {
                        float barX = left ? visible.left() : visible.right() - BAR_WIDTH;
                        waveLine(renderer, barX, visible.top() - overlap, BAR_WIDTH, visible.bottom(), originY, primary, secondary, phase);
                    }
                    float textY = visible.top() + textOffsetY;
                    float textX = visible.left() + textOffsetX;
                    float nameX = left ? textX + row.suffixWidth() : textX;
                    float suffixX = left ? textX : textX + row.nameWidth();
                    renderer.text.drawColored(row.name(), nameX, textY, FONT_SIZE,
                            (glyphX, glyphY) -> ThemeColors.wave(primary, secondary, glyphY - originY, phase));
                    renderer.text.draw(row.suffix(), suffixX, textY, FONT_SIZE, 0xFFB8B7BE);
                }
            }
            if (border.get()) drawBorder(renderer, visibleRows, radius, pixel, originY, primary, secondary, phase);
        } finally {
            pose.popMatrix();
        }
    }

    private float barWidth() {
        return accentBar.get() ? BAR_WIDTH : 0;
    }

    private boolean showsBar() {
        return accentBar.get() && !border.get();
    }

    private static void squareBarSide(float[] corners, float[] fillets, boolean left) {
        int top = left ? 0 : 1;
        int bottom = left ? 3 : 2;
        corners[top] = corners[bottom] = 0;
        fillets[top] = fillets[bottom] = 0;
    }

    private static void drawBorder(Renderer2D renderer, List<VisibleRow> rows, float radius, float pixel,
                                   float originY, int primary, int secondary, float phase) {
        float line = Math.max(1, Math.round(BORDER_WIDTH / pixel)) * pixel;
        var boxes = new ArrayList<BorderBox>();
        for (var row : rows) {
            if (row.present()) {
                boxes.add(new BorderBox(row.shownLeft(), row.top(), row.shownRight(), row.bottom(), row.amount()));
            }
        }
        boxes.sort(Comparator.comparingDouble(BorderBox::top));
        for (int i = 1; i < boxes.size(); i++) {
            var box = boxes.get(i);
            float joined = boxes.get(i - 1).bottom();
            if (Math.abs(box.top() - joined) < MAX_BRIDGE) {
                boxes.set(i, new BorderBox(box.left(), joined, box.right(), box.bottom(), box.amount()));
            }
        }
        if (radius > 0) {
            boxes.removeIf(box -> box.right() - box.left() < radius * 2);
            int first = 0;
            for (int i = 1; i <= boxes.size(); i++) {
                if (i < boxes.size() && boxes.get(i).top() == boxes.get(i - 1).bottom()) continue;
                roundedOutline(renderer, boxes.subList(first, i), radius, line, originY, primary, secondary, phase);
                first = i;
            }
            return;
        }
        for (int i = 0; i < boxes.size(); i++) {
            var box = boxes.get(i);
            var above = i > 0 && boxes.get(i - 1).bottom() == box.top() ? boxes.get(i - 1) : null;
            var below = i + 1 < boxes.size() && boxes.get(i + 1).top() == box.bottom() ? boxes.get(i + 1) : null;
            try (var fade = renderer.pushOpacity(FrameClock.smoothStep(Math.clamp(box.amount() * 1.6f, 0, 1)))) {
                waveLine(renderer, box.left(), box.top(), line, box.bottom(), originY, primary, secondary, phase);
                waveLine(renderer, box.right() - line, box.top(), line, box.bottom(), originY, primary, secondary, phase);
                edge(renderer, box, above, box.top(), line, originY, primary, secondary, phase);
                edge(renderer, box, below, box.bottom() - line, line, originY, primary, secondary, phase);
            }
        }
    }

    private static void edge(Renderer2D renderer, BorderBox box, BorderBox neighbor, float y, float line, float originY,
                             int primary, int secondary, float phase) {
        int color = ThemeColors.wave(primary, secondary, y + line / 2 - originY, phase);
        if (neighbor == null) {
            renderer.fill(box.left(), y, box.right() - box.left(), line, color);
            return;
        }
        if (neighbor.left() > box.left()) {
            float end = Math.min(neighbor.left() + line, box.right());
            renderer.fill(box.left(), y, end - box.left(), line, color);
        }
        if (neighbor.right() < box.right()) {
            float start = Math.max(neighbor.right() - line, box.left());
            renderer.fill(start, y, box.right() - start, line, color);
        }
    }

    private static void roundedOutline(Renderer2D renderer, List<BorderBox> boxes, float radius, float line, float originY,
                                       int primary, int secondary, float phase) {
        var outline = RowShapes.outline(boxes.stream()
                .map(box -> new RowShapes.Slot(box.top(), box.bottom(), box.left(), box.right(), 1, false, false))
                .toList(), radius, line, BAR_SLICE);
        float left = Float.MAX_VALUE;
        float right = -Float.MAX_VALUE;
        for (var box : boxes) {
            left = Math.min(left, box.left());
            right = Math.max(right, box.right());
        }
        float top = boxes.getFirst().top();
        float bottom = boxes.getLast().bottom();
        renderer.sdf.dockedPolyline(left - line, top - line, right - left + line * 2, bottom - top + line * 2, 0,
                index -> outlineColor(boxes, outline.ys()[index], originY, primary, secondary, phase), 0,
                outline.xs(), outline.ys(), outline.xs().length, line);
    }

    private static int outlineColor(List<BorderBox> boxes, float y, float originY, int primary, int secondary, float phase) {
        float amount = boxes.getLast().amount();
        for (var box : boxes) {
            if (y < box.bottom()) {
                amount = box.amount();
                break;
            }
        }
        int color = ThemeColors.wave(primary, secondary, y - originY, phase);
        int alpha = Math.round((color >>> 24) * FrameClock.smoothStep(Math.clamp(amount * 1.6f, 0, 1)));
        return alpha << 24 | color & 0xFFFFFF;
    }

    private static float snap(float value, float pixel) {
        return Math.round(value / pixel) * pixel;
    }

    private static void waveLine(Renderer2D renderer, float x, float top, float width, float bottom, float originY,
                                 int primary, int secondary, float phase) {
        float sliceBottom;
        for (float y = top; y < bottom; y = sliceBottom) {
            sliceBottom = bottom - y < BAR_SLICE * 1.5f ? bottom : y + BAR_SLICE;
            int topColor = ThemeColors.wave(primary, secondary, y - originY, phase);
            int bottomColor = ThemeColors.wave(primary, secondary, sliceBottom - originY, phase);
            renderer.gradient(x, y, width, sliceBottom - y, topColor, bottomColor, bottomColor, topColor);
        }
    }

    private static float overlap(VisibleRow upper, VisibleRow lower, float seam) {
        if (!upper.present() || !lower.present()) return 0;
        float gap = lower.top() - upper.bottom();
        return gap > -0.5f && gap < MAX_BRIDGE ? Math.max(gap, 0) + seam : 0;
    }

    private static void linear(SpringAnimation animation, float target, float rate, float delta) {
        float value = animation.value();
        float step = rate * delta;
        animation.reset(Math.abs(target - value) <= step ? target : value + Math.signum(target - value) * step);
    }

    private Entry entry() {
        var entry = new Entry();
        if (pop.opening()) {
            entry.visibility.reset(1);
            entry.space.reset(1);
        }
        return entry;
    }

    private static boolean listed(Module module) {
        return module.category() != Category.RENDER && !(module instanceof ClickGuiModule);
    }

    private static boolean shown(Object key, boolean preview) {
        return key instanceof Module module ? module.isEnabled() : preview;
    }

    private String suffix(Module module, boolean left) {
        String mode = mode(module);
        if (mode.isEmpty()) return "";
        return left ? mode + " " : " " + mode;
    }

    private String mode(Module module) {
        if (!modes.get()) return "";
        ModeSetting primary = null;
        for (var setting : module.settings()) {
            if (!(setting instanceof ModeSetting mode) || !setting.isVisible() || HIDDEN_MODES.contains(setting.name())
                    || EMPTY_CHOICES.contains(mode.selectedChoice().toLowerCase(Locale.ROOT))) continue;
            if (setting.name().equals("Mode")) return mode.selectedChoice();
            if (primary == null && setting.name().toLowerCase(Locale.ROOT).endsWith("mode")) primary = mode;
        }
        return primary == null ? "" : primary.selectedChoice();
    }

    private void clear() {
        entries.clear();
        placement.clearSize();
        clock.reset();
        stopDragging();
    }

    @Override
    public float cornerRadius() {
        return 0;
    }

    @Override
    public HudPlacement placement() {
        return placement;
    }

    @Override
    protected void onEnable() {
        clear();
        pop.reset();
    }

    @Override
    protected void onDisable() {
        pop.close();
        stopDragging();
    }

    private static final class Entry {
        private final SpringAnimation visibility = new SpringAnimation();
        private final SpringAnimation y = new SpringAnimation();
        private final SpringAnimation space = new SpringAnimation();
        private boolean placed;
        private boolean leaving;

        float space() {
            return Math.clamp(space.value(), 0, 1);
        }

        boolean occupies() {
            return !leaving || visibility.value() > RELEASE;
        }
    }

    private record Row(String name, String suffix, float nameWidth, float suffixWidth, float width, Entry entry) {
    }

    private record BorderBox(float left, float top, float right, float bottom, float amount) {
    }

    private record VisibleRow(Row row, float left, float top, float right, float bottom,
                              float restingLeft, float restingRight, float amount) {
        float shownLeft() {
            return Math.max(left, restingLeft);
        }

        float shownRight() {
            return Math.min(right, restingRight);
        }

        boolean present() {
            return shownRight() - shownLeft() >= 0.5f;
        }
    }
}
