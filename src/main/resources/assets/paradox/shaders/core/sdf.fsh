#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform DynamicTransforms { mat4 ModelViewMat; mat4 TextureMat; vec4 ColorModulator; vec3 ModelOffset; };
layout(location=0) in vec2 localPosition;
layout(location=1) flat in vec2 size;
layout(location=2) flat in vec4 params;
layout(location=3) in vec4 vertexColor;
layout(location=0) out vec4 fragColor;
vec2 gaussianCdf(vec2 value) {
    vec2 t = 1.0 / (1.0 + 0.2316419 * abs(value));
    vec2 density = 0.39894228 * exp(-0.5 * value * value);
    vec2 tail = density * t * (0.31938153 + t * (-0.35656378 + t *
            (1.78147794 + t * (-1.82125598 + t * 1.33027443))));
    return mix(tail, 1.0 - tail, step(vec2(0.0), value));
}
float cornerInset(float radius, float side) {
    float corner = max(radius - side, 0.0);
    return radius - sqrt(max(radius * radius - corner * corner, 0.0));
}
float roundedSlice(vec2 point, vec2 extent, vec4 radii, float sigma, float x) {
    bool leftHalf = x < extent.x * 0.5;
    float side = leftHalf ? x : extent.x - x;
    float top = cornerInset(leftHalf ? radii.x : radii.y, side);
    float bottom = cornerInset(leftHalf ? radii.w : radii.z, side);
    vec2 vertical = gaussianCdf(vec2(point.y - top, point.y - extent.y + bottom) / sigma);
    float offset = (x - point.x) / sigma;
    return (vertical.x - vertical.y) * 0.39894228 * exp(-0.5 * offset * offset) / sigma;
}
float roundedGaussian(vec2 point, vec2 extent, vec4 radii, float sigma) {
    if (max(max(radii.x, radii.y), max(radii.z, radii.w)) == 0.0) {
        vec2 integral = gaussianCdf(point / sigma) - gaussianCdf((point - extent) / sigma);
        return clamp(integral.x * integral.y, 0.0, 1.0);
    }
    const float nodes[8] = float[8](0.09501251, 0.28160355, 0.45801678, 0.61787624,
            0.75540441, 0.86563120, 0.94457502, 0.98940093);
    const float weights[8] = float[8](0.18945061, 0.18260342, 0.16915652, 0.14959599,
            0.12462897, 0.09515851, 0.06225352, 0.02715246);
    float left = max(0.0, point.x - sigma * 4.0);
    float right = min(extent.x, point.x + sigma * 4.0);
    if (right <= left) return 0.0;
    float center = (left + right) * 0.5;
    float halfWidth = (right - left) * 0.5;
    float integral = 0.0;
    for (int i = 0; i < 8; i++) {
        float offset = halfWidth * nodes[i];
        integral += weights[i] * (roundedSlice(point, extent, radii, sigma, center - offset)
                + roundedSlice(point, extent, radii, sigma, center + offset));
    }
    return clamp(integral * halfWidth, 0.0, 1.0);
}
float fillet(vec2 p, vec2 corner, vec2 direction, float radius, bool horizontal, float overhang) {
    vec2 center = horizontal ? corner + vec2(0.0, direction.y * (radius - overhang) * 0.5)
            : corner + vec2(direction.x * (radius - overhang) * 0.5, 0.0);
    vec2 extent = horizontal ? vec2(radius, (radius + overhang) * 0.5) : vec2((radius + overhang) * 0.5, radius);
    vec2 q = abs(p - center) - extent;
    float box = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0);
    return max(box, radius - length(p - corner - direction * radius));
}
float dockedDistance(vec2 p, vec2 extent, float radius, int edges, float overhang) {
    bool left = (edges & 1) != 0;
    bool top = (edges & 2) != 0;
    bool right = (edges & 4) != 0;
    bool bottom = (edges & 8) != 0;
    vec2 centered = p - extent * 0.5;
    bool square = centered.x < 0.0 ? (centered.y < 0.0 ? left || top : left || bottom)
            : (centered.y < 0.0 ? right || top : right || bottom);
    float corner = square ? 0.0 : radius;
    vec2 low = vec2(left ? -overhang : 0.0, top ? -overhang : 0.0);
    vec2 high = extent + vec2(right ? overhang : 0.0, bottom ? overhang : 0.0);
    vec2 q = abs(p - (low + high) * 0.5) - ((high - low) * 0.5 - corner);
    float distance = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - corner;
    if (radius <= 0.0) return distance;
    if (top) distance = min(distance, min(fillet(p, vec2(0.0), vec2(-1.0, 1.0), radius, true, overhang),
            fillet(p, vec2(extent.x, 0.0), vec2(1.0, 1.0), radius, true, overhang)));
    if (bottom) distance = min(distance, min(fillet(p, vec2(0.0, extent.y), vec2(-1.0, -1.0), radius, true, overhang),
            fillet(p, extent, vec2(1.0, -1.0), radius, true, overhang)));
    if (left) distance = min(distance, min(fillet(p, vec2(0.0), vec2(1.0, -1.0), radius, false, overhang),
            fillet(p, vec2(0.0, extent.y), vec2(1.0, 1.0), radius, false, overhang)));
    if (right) distance = min(distance, min(fillet(p, vec2(extent.x, 0.0), vec2(-1.0, -1.0), radius, false, overhang),
            fillet(p, extent, vec2(-1.0, 1.0), radius, false, overhang)));
    return distance;
}
float shapeDistance(vec2 p, int kind) {
    int type = kind & 15;
    if (type == 7) return dockedDistance(p, size, params.x, kind >> 4, 0.0);
    if (type == 6) {
        float docked = dockedDistance(p, size, params.x, kind >> 4, params.x * 2.0 + 2.0);
        return max(-docked, docked - params.y);
    }
    vec2 q = abs(p - size * 0.5) - (size * 0.5 - params.x);
    float distance = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - params.x;
    if (kind == 4) return -distance;
    if (kind == 1) return max(distance, -distance - params.y);
    return distance;
}
float coverage(vec2 p, int kind, vec2 dx, vec2 dy) {
    float reach = max(length(dx) + length(dy), 0.0001);
    float center = shapeDistance(p, kind);
    if (center >= reach) return 0.0;
    if (center <= -reach) return 1.0;
    float soft = 0.125 * max(max(length(dx), length(dy)), 0.0001);
    float sum = 0.0;
    for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
            vec2 offset = (float(x) - 1.5) * 0.25 * dx + (float(y) - 1.5) * 0.25 * dy;
            sum += smoothstep(soft, -soft, shapeDistance(p + offset, kind));
        }
    }
    return sum * 0.0625;
}
void main() {
    int kind = int(params.w + 0.5);
    vec2 dx = dFdx(localPosition);
    vec2 dy = dFdy(localPosition);
    float alpha = kind == 5
            ? roundedGaussian(localPosition - vec2(0.0, max(params.z, 0.001) * 0.45), size, vec4(params.x), max(params.z, 0.001))
            : coverage(localPosition, kind, dx, dy);
    fragColor = vertexColor * ColorModulator;
    fragColor.a *= alpha;
    if (fragColor.a < 0.001) discard;
}
