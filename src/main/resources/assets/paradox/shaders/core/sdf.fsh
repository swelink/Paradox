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
float boxShadow(vec2 point, vec2 extent, float sigma) {
    vec2 integral = gaussianCdf(point / sigma) - gaussianCdf((point - extent) / sigma);
    return clamp(integral.x * integral.y, 0.0, 1.0);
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
    float pixel = max(length(vec2(length(dx), length(dy))) * 0.70710678, 0.0001);
    return clamp(0.5 - shapeDistance(p, kind) / pixel, 0.0, 1.0);
}
float outside(vec2 p, vec2 dx, vec2 dy) {
    float pixel = max(length(vec2(length(dx), length(dy))) * 0.70710678, 0.0001);
    return clamp(shapeDistance(p, 0) / pixel + 1.0, 0.0, 1.0);
}
void main() {
    int kind = int(params.w + 0.5);
    vec2 dx = dFdx(localPosition);
    vec2 dy = dFdy(localPosition);
    float alpha = kind == 5
            ? boxShadow(localPosition - vec2(0.0, max(params.z, 0.001) * 0.45), size, max(params.z, 0.001))
            : coverage(localPosition, kind, dx, dy);
    if (kind == 5 && params.y > 0.0) alpha *= outside(localPosition, dx, dy);
    fragColor = vertexColor * ColorModulator;
    fragColor.a *= alpha;
    if (fragColor.a < 0.001) discard;
}
