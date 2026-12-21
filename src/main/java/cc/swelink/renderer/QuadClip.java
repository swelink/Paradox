package cc.swelink.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import org.joml.Matrix3x2fc;

import java.util.List;

final class QuadClip {
    record Shape(float left, float top, float right, float bottom, float radius) {
        float edgeInset(float y) {
            float dy = y < top + radius ? top + radius - y : y > bottom - radius ? y - (bottom - radius) : 0;
            if (dy <= 0) return 0;
            if (dy >= radius) return radius;
            return radius - (float) Math.sqrt(radius * radius - dy * dy);
        }

        boolean inCornerRows(float y0, float y1) {
            return radius > 0 && (y0 < top + radius || y1 > bottom - radius);
        }

        boolean touchesCorner(float x0, float y0, float x1, float y1) {
            return inCornerRows(y0, y1) && (x0 < left + radius || x1 > right - radius);
        }

        float distance(float x, float y) {
            float qx = Math.abs(x - (left + right) / 2) - ((right - left) / 2 - radius);
            float qy = Math.abs(y - (top + bottom) / 2) - ((bottom - top) / 2 - radius);
            float ox = Math.max(qx, 0);
            float oy = Math.max(qy, 0);
            return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0) - radius;
        }
    }

    @FunctionalInterface
    interface Color {
        int at(float localX, float localY);
    }

    @FunctionalInterface
    interface Sink {
        void rect(float left, float top, float right, float bottom,
                  float topLeft, float bottomLeft, float bottomRight, float topRight);
    }

    private QuadClip() {
    }

    static int fade(int color, float alpha) {
        if (alpha >= 1) return color;
        return Math.round((color >>> 24) * Math.max(0, alpha)) << 24 | color & 0xFFFFFF;
    }

    static void quad(VertexConsumer vertices, Matrix3x2fc pose, List<Shape> shapes, float left, float top, float right,
                     float bottom, float u0, float v0, float u1, float v1, Color color) {
        rects(pose, shapes, left, top, right, bottom, (x0, y0, x1, y1, a00, a01, a11, a10) -> {
            float clipU0 = lerp(u0, u1, (x0 - left) / (right - left));
            float clipU1 = lerp(u0, u1, (x1 - left) / (right - left));
            float clipV0 = lerp(v0, v1, (y0 - top) / (bottom - top));
            float clipV1 = lerp(v0, v1, (y1 - top) / (bottom - top));
            vertices.addVertexWith2DPose(pose, x0, y0).setUv(clipU0, clipV0).setColor(fade(color.at(x0, y0), a00));
            vertices.addVertexWith2DPose(pose, x0, y1).setUv(clipU0, clipV1).setColor(fade(color.at(x0, y1), a01));
            vertices.addVertexWith2DPose(pose, x1, y1).setUv(clipU1, clipV1).setColor(fade(color.at(x1, y1), a11));
            vertices.addVertexWith2DPose(pose, x1, y0).setUv(clipU1, clipV0).setColor(fade(color.at(x1, y0), a10));
        });
    }

    static void rects(Matrix3x2fc pose, List<Shape> shapes, float left, float top, float right, float bottom, Sink sink) {
        if (!shapes.isEmpty() && (pose.m01() != 0 || pose.m10() != 0)) {
            transformed(pose, shapes, left, top, right, bottom, sink);
            return;
        }
        if (shapes.isEmpty() || pose.m00() <= 0 || pose.m11() <= 0) {
            sink.rect(left, top, right, bottom, 1, 1, 1, 1);
            return;
        }
        var clip = new Clip(pose, shapes, sink);
        clip.run(left * clip.sx + clip.tx, top * clip.sy + clip.ty, right * clip.sx + clip.tx, bottom * clip.sy + clip.ty);
    }

    private static final class Clip {
        final float sx;
        final float sy;
        final float tx;
        final float ty;
        final List<Shape> shapes;
        final Sink sink;
        final float pixel;
        final float half;
        final float cell;

        Clip(Matrix3x2fc pose, List<Shape> shapes, Sink sink) {
            sx = pose.m00();
            sy = pose.m11();
            tx = pose.m20();
            ty = pose.m21();
            this.shapes = shapes;
            this.sink = sink;
            pixel = 1f / Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
            half = pixel / 2;
            cell = half;
        }

        void run(float screenLeft, float screenTop, float screenRight, float screenBottom) {
            float x0 = screenLeft, x1 = screenRight, y0 = screenTop, y1 = screenBottom;
            float hardX0 = screenLeft, hardX1 = screenRight;
            boolean corners = false;
            for (Shape shape : shapes) {
                float grow = shape.radius > 0 ? half : 0;
                x0 = Math.max(x0, shape.left - grow);
                x1 = Math.min(x1, shape.right + grow);
                y0 = Math.max(y0, shape.top - grow);
                y1 = Math.min(y1, shape.bottom + grow);
                hardX0 = Math.max(hardX0, shape.left);
                hardX1 = Math.min(hardX1, shape.right);
            }
            if (x1 <= x0 || y1 <= y0) return;
            for (Shape shape : shapes) corners |= shape.touchesCorner(x0, y0, x1, y1);
            if (!corners) {
                float hardY0 = screenTop, hardY1 = screenBottom;
                for (Shape shape : shapes) {
                    hardY0 = Math.max(hardY0, shape.top);
                    hardY1 = Math.min(hardY1, shape.bottom);
                }
                if (hardX1 > hardX0 && hardY1 > hardY0) emit(hardX0, hardY0, hardX1, hardY1, 1, 1, 1, 1);
                return;
            }
            float pendingTop = Float.NaN;
            float pendingBottom = Float.NaN;
            for (float rowTop = y0; rowTop < y1; rowTop += cell) {
                float rowBottom = Math.min(y1, rowTop + cell);
                boolean zone = false;
                for (Shape shape : shapes) zone |= shape.inCornerRows(rowTop, rowBottom);
                if (!zone) {
                    if (Float.isNaN(pendingTop)) pendingTop = rowTop;
                    pendingBottom = rowBottom;
                    continue;
                }
                if (!Float.isNaN(pendingTop)) {
                    if (hardX1 > hardX0) emit(hardX0, pendingTop, hardX1, pendingBottom, 1, 1, 1, 1);
                    pendingTop = Float.NaN;
                }
                row(x0, x1, rowTop, rowBottom);
            }
            if (!Float.isNaN(pendingTop) && hardX1 > hardX0) emit(hardX0, pendingTop, hardX1, pendingBottom, 1, 1, 1, 1);
        }

        private void row(float x0, float x1, float top, float bottom) {
            float leftStart = Float.MAX_VALUE, leftEnd = -Float.MAX_VALUE;
            float rightStart = Float.MAX_VALUE, rightEnd = -Float.MAX_VALUE;
            for (Shape shape : shapes) {
                if (!shape.inCornerRows(top, bottom)) continue;
                float a = shape.edgeInset(top);
                float b = shape.edgeInset(bottom);
                float near = Math.min(a, b) - half - cell;
                float far = Math.max(a, b) + half + cell;
                leftStart = Math.min(leftStart, shape.left + near);
                leftEnd = Math.max(leftEnd, shape.left + far);
                rightStart = Math.min(rightStart, shape.right - far);
                rightEnd = Math.max(rightEnd, shape.right - near);
            }
            if (leftEnd >= rightStart) {
                cells(Math.max(x0, leftStart), Math.min(x1, rightEnd), top, bottom);
                return;
            }
            cells(Math.max(x0, leftStart), Math.min(x1, leftEnd), top, bottom);
            float middleLeft = Math.max(x0, leftEnd), middleRight = Math.min(x1, rightStart);
            if (middleRight > middleLeft) covered(middleLeft, top, middleRight, bottom);
            cells(Math.max(x0, rightStart), Math.min(x1, rightEnd), top, bottom);
        }

        private void cells(float from, float to, float top, float bottom) {
            for (float x = from; x < to; x += cell) covered(x, top, Math.min(to, x + cell), bottom);
        }

        private void covered(float x0, float y0, float x1, float y1) {
            float a00 = coverage(x0, y0), a01 = coverage(x0, y1), a11 = coverage(x1, y1), a10 = coverage(x1, y0);
            if (a00 <= 0 && a01 <= 0 && a11 <= 0 && a10 <= 0) return;
            emit(x0, y0, x1, y1, a00, a01, a11, a10);
        }

        private float coverage(float x, float y) {
            float result = 1;
            for (Shape shape : shapes) {
                if (shape.radius <= 0) continue;
                result *= Math.clamp(0.5f - shape.distance(x, y) / pixel, 0, 1);
            }
            return result;
        }

        private void emit(float x0, float y0, float x1, float y1, float a00, float a01, float a11, float a10) {
            sink.rect((x0 - tx) / sx, (y0 - ty) / sy, (x1 - tx) / sx, (y1 - ty) / sy, a00, a01, a11, a10);
        }
    }

    private static final int MAX_TRANSFORMED_CELLS = 48;

    private static void transformed(Matrix3x2fc pose, List<Shape> shapes, float left, float top, float right,
                                    float bottom, Sink sink) {
        float[] xs = {left, left, right, right};
        float[] ys = {top, bottom, bottom, top};
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            float sx = screenX(pose, xs[i], ys[i]);
            float sy = screenY(pose, xs[i], ys[i]);
            minX = Math.min(minX, sx);
            maxX = Math.max(maxX, sx);
            minY = Math.min(minY, sy);
            maxY = Math.max(maxY, sy);
        }
        boolean clipped = false;
        for (Shape shape : shapes) {
            if (maxX <= shape.left || minX >= shape.right || maxY <= shape.top || minY >= shape.bottom) return;
            clipped |= shape.touchesCorner(minX, minY, maxX, maxY)
                    || minX < shape.left || maxX > shape.right || minY < shape.top || maxY > shape.bottom;
        }
        if (!clipped) {
            sink.rect(left, top, right, bottom, 1, 1, 1, 1);
            return;
        }
        float pixel = 1f / Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
        float scale = (float) Math.sqrt(Math.abs(pose.m00() * pose.m11() - pose.m01() * pose.m10()));
        float cell = pixel / 2;
        int columns = Math.clamp((int) Math.ceil((right - left) * scale / cell), 1, MAX_TRANSFORMED_CELLS);
        int rows = Math.clamp((int) Math.ceil((bottom - top) * scale / cell), 1, MAX_TRANSFORMED_CELLS);
        for (int row = 0; row < rows; row++) {
            float y0 = lerp(top, bottom, row / (float) rows);
            float y1 = lerp(top, bottom, (row + 1) / (float) rows);
            for (int column = 0; column < columns; column++) {
                float x0 = lerp(left, right, column / (float) columns);
                float x1 = lerp(left, right, (column + 1) / (float) columns);
                float a00 = coverage(pose, shapes, pixel, x0, y0);
                float a01 = coverage(pose, shapes, pixel, x0, y1);
                float a11 = coverage(pose, shapes, pixel, x1, y1);
                float a10 = coverage(pose, shapes, pixel, x1, y0);
                if (a00 <= 0 && a01 <= 0 && a11 <= 0 && a10 <= 0) continue;
                sink.rect(x0, y0, x1, y1, a00, a01, a11, a10);
            }
        }
    }

    private static float coverage(Matrix3x2fc pose, List<Shape> shapes, float pixel, float localX, float localY) {
        float x = screenX(pose, localX, localY);
        float y = screenY(pose, localX, localY);
        float result = 1;
        for (Shape shape : shapes) {
            result *= Math.clamp(0.5f - shape.distance(x, y) / pixel, 0, 1);
        }
        return result;
    }

    private static float screenX(Matrix3x2fc pose, float x, float y) {
        return pose.m00() * x + pose.m10() * y + pose.m20();
    }

    private static float screenY(Matrix3x2fc pose, float x, float y) {
        return pose.m01() * x + pose.m11() * y + pose.m21();
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
