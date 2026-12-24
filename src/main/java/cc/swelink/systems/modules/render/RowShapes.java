package cc.swelink.systems.modules.render;

import java.util.ArrayList;
import java.util.List;

final class RowShapes {
    private static final int ARC_SEGMENTS = 8;
    private static final float MIN_STEP = 0.01f;

    private RowShapes() {
    }

    record Slot(float top, float bottom, float left, float right, float weight, boolean dockLeft, boolean dockRight) {
    }

    record Outline(float[] xs, float[] ys) {
    }

    private record Corner(float x, float y, float radius) {
    }

    static Outline outline(List<Slot> slots, float radius, float line, float spacing) {
        float half = line / 2;
        Slot first = slots.getFirst();
        Slot last = slots.getLast();
        float firstRadius = Math.max(0, Math.min(radius, (first.right() - first.left()) / 2) - half);
        float lastRadius = Math.max(0, Math.min(radius, (last.right() - last.left()) / 2) - half);
        var corners = new ArrayList<Corner>();
        corners.add(new Corner((first.left() + first.right()) / 2, first.top() + half, 0));
        corners.add(new Corner(first.right() - half, first.top() + half, firstRadius));
        for (int i = 0; i + 1 < slots.size(); i++) {
            float x = slots.get(i).right();
            float next = slots.get(i + 1).right();
            step(corners, x - half, next - half, slots.get(i).bottom(), x > next, true, radius, half);
        }
        corners.add(new Corner(last.right() - half, last.bottom() - half, lastRadius));
        corners.add(new Corner(last.left() + half, last.bottom() - half, lastRadius));
        for (int i = slots.size() - 1; i > 0; i--) {
            float x = slots.get(i).left();
            float next = slots.get(i - 1).left();
            step(corners, x + half, next + half, slots.get(i).top(), x < next, false, radius, half);
        }
        corners.add(new Corner(first.left() + half, first.top() + half, firstRadius));
        corners.add(corners.getFirst());
        return trace(corners, spacing);
    }

    private static void step(List<Corner> corners, float from, float to, float seam, boolean narrowing, boolean down,
                             float radius, float half) {
        float size = Math.min(radius, Math.abs(to - from) / 2);
        if (size < MIN_STEP) return;
        float shift = Math.min(half, size / 2);
        float y = narrowing == down ? seam - half : seam + half;
        corners.add(new Corner(from, y, narrowing ? size - shift : size + shift));
        corners.add(new Corner(to, y, narrowing ? size + shift : size - shift));
    }

    private static Outline trace(List<Corner> corners, float spacing) {
        var points = new ArrayList<float[]>();
        points.add(new float[] {corners.getFirst().x(), corners.getFirst().y()});
        for (int i = 1; i + 1 < corners.size(); i++) {
            Corner corner = corners.get(i);
            float inX = direction(corner.x() - corners.get(i - 1).x());
            float inY = direction(corner.y() - corners.get(i - 1).y());
            float outX = direction(corners.get(i + 1).x() - corner.x());
            float outY = direction(corners.get(i + 1).y() - corner.y());
            for (int segment = 0; segment <= ARC_SEGMENTS; segment++) {
                double angle = Math.PI / 2 * segment / ARC_SEGMENTS;
                float before = corner.radius() * (float) (1 - Math.sin(angle));
                float after = corner.radius() * (float) (1 - Math.cos(angle));
                extend(points, corner.x() - inX * before + outX * after, corner.y() - inY * before + outY * after, spacing);
            }
        }
        extend(points, corners.getLast().x(), corners.getLast().y(), spacing);
        var xs = new float[points.size()];
        var ys = new float[points.size()];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = points.get(i)[0];
            ys[i] = points.get(i)[1];
        }
        return new Outline(xs, ys);
    }

    private static float direction(float distance) {
        return Math.abs(distance) < MIN_STEP * 2 ? 0 : Math.signum(distance);
    }

    private static void extend(List<float[]> points, float x, float y, float spacing) {
        float[] last = points.getLast();
        float dx = x - last[0];
        float dy = y - last[1];
        if (Math.abs(dx) + Math.abs(dy) < 0.001f) return;
        int pieces = Math.max(1, (int) Math.ceil(Math.abs(dy) / spacing));
        for (int i = 1; i <= pieces; i++) {
            points.add(new float[] {last[0] + dx * i / pieces, last[1] + dy * i / pieces});
        }
    }

    static float[] corners(List<Slot> slots, int index, float radius, float screenTop, float screenBottom) {
        return new float[] {
                corner(slots, index, -1, true, radius, screenTop),
                corner(slots, index, -1, false, radius, screenTop),
                corner(slots, index, 1, false, radius, screenBottom),
                corner(slots, index, 1, true, radius, screenBottom)
        };
    }

    private static float corner(List<Slot> slots, int index, int direction, boolean left, float radius, float screen) {
        Slot slot = slots.get(index);
        boolean docked = left ? slot.dockLeft() : slot.dockRight();
        float apart = docked ? 0 : radius;
        float reach = slot.bottom() - slot.top();
        float remaining = 1;
        float value = 0;
        for (int i = index + direction; i >= 0 && i < slots.size(); i += direction) {
            Slot other = slots.get(i);
            float share = remaining * other.weight();
            float step = left ? other.left() - slot.left() : slot.right() - other.right();
            float size = Math.min(radius, Math.abs(step) / 2);
            float gap = direction > 0 ? other.top() - slot.bottom() : slot.top() - other.bottom();
            float near = closeness(gap, reach);
            value += share * (step > 0 ? lerp(apart, size, near) : lerp(apart, -size, touching(near)));
            remaining -= share;
        }
        return lerp(apart, value + remaining * end(slot, direction, docked, radius, screen, reach), slot.weight());
    }

    private static float end(Slot slot, int direction, boolean docked, float radius, float screen, float reach) {
        boolean touching = !Float.isNaN(screen);
        if (docked) return touching ? 0 : -radius;
        if (!touching) return radius;
        return lerp(radius, -radius, touching(closeness(direction > 0 ? screen - slot.bottom() : slot.top() - screen, reach)));
    }

    private static float closeness(float gap, float reach) {
        return Math.clamp(1 - Math.abs(gap) / reach, 0, 1);
    }

    private static float touching(float closeness) {
        float squared = closeness * closeness;
        return squared * squared * squared;
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
