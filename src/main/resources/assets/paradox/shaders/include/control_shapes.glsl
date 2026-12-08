float controlDistance(vec2 p, vec2 extent, float radius) {
    vec2 q = abs(p - extent * 0.5) - extent * 0.5 + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}
float controlCoverage(vec2 p, vec2 extent, float radius) {
    vec2 dx = dFdx(p);
    vec2 dy = dFdy(p);
    float reach = max(length(dx) + length(dy), 0.0001);
    float center = controlDistance(p, extent, radius);
    if (center >= reach) return 0.0;
    if (center <= -reach) return 1.0;
    float soft = 0.125 * max(max(length(dx), length(dy)), 0.0001);
    float sum = 0.0;
    for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
            vec2 offset = (float(x) - 1.5) * 0.25 * dx + (float(y) - 1.5) * 0.25 * dy;
            sum += smoothstep(soft, -soft, controlDistance(p + offset, extent, radius));
        }
    }
    return sum * 0.0625;
}
vec3 controlHue(float hue) {
    return clamp(abs(fract(hue + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
}
