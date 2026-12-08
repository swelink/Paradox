bool ambienceRay(vec2 uv, out vec3 direction, out float distance, out bool sky) {
    float depth = texture(DepthSampler, uv).r;
    bool zeroToOne = Config.w > 0.5;
    sky = depth <= 0.0 || depth >= 1.0;
    float clipDepth = sky ? (zeroToOne ? 0.5 : 0.0) : (zeroToOne ? depth : depth * 2.0 - 1.0);
    vec4 world = InverseViewProjection * vec4(uv * 2.0 - 1.0, clipDepth, 1.0);
    direction = vec3(0.0, 0.0, 1.0);
    distance = 0.0;
    if (abs(world.w) <= 0.000001) return false;
    vec3 position = world.xyz / world.w;
    direction = normalize(position);
    distance = sky ? 1.0e6 : length(position);
    return true;
}
float ambienceKey(float distance, bool sky) {
    return sky ? 1.0 : distance / (distance + max(Config.y, 1.0));
}
