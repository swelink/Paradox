float controlDistance(vec2 p, vec2 extent, float radius) {
    vec2 q = abs(p - extent * 0.5) - extent * 0.5 + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}
float controlCoverage(vec2 p, vec2 extent, float radius) {
    float pixel = max(length(vec2(length(dFdx(p)), length(dFdy(p)))) * 0.70710678, 0.0001);
    return clamp(0.5 - controlDistance(p, extent, radius) / pixel, 0.0, 1.0);
}
vec3 controlHue(float hue) {
    return clamp(abs(fract(hue + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
}
