#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
uniform sampler2D GlowSampler;
layout(std140) uniform GlowConfig { vec4 Settings; };
layout(std140) uniform GlowTint { vec4 Tint; };
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
const int DIRECTIONS = 16;
const float TAU = 6.2831853;
float edgeDistance(vec2 pixel, float width) {
    for (float radius = 0.5; radius <= width + 1.0; radius += 0.5) {
        for (int i = 0; i < DIRECTIONS; i++) {
            float angle = TAU * float(i) / float(DIRECTIONS);
            vec2 uv = clamp(texCoord + vec2(cos(angle), sin(angle)) * pixel * radius, pixel * 0.5, vec2(1.0) - pixel * 0.5);
            if (texture(InSampler, uv).a < 0.5) return radius;
        }
    }
    return width + 1.0;
}
void main() {
    vec2 pixel = 1.0 / vec2(textureSize(InSampler, 0));
    vec4 body = texture(InSampler, texCoord);
    vec4 bloom = texture(GlowSampler, texCoord);
    vec3 glowColor = (bloom.a > 0.0001 ? bloom.rgb / bloom.a : vec3(0.0)) * Tint.rgb;
    vec3 bodyColor = body.a > 0.0001 ? body.rgb * Tint.rgb : glowColor;
    float halo = (1.0 - exp(-bloom.a * Settings.x * 4.0)) * (1.0 - body.a);
    halo *= halo * (3.0 - 2.0 * halo);
    float rim = 0.0;
    if (Settings.z > 0.0 && body.a > 0.0) {
        rim = body.a * (1.0 - smoothstep(Settings.z - 0.5, Settings.z + 0.5, edgeDistance(pixel, Settings.z)));
    }
    float innerGlow = body.a * (1.0 - smoothstep(0.35, 0.95, bloom.a)) * Settings.x * 0.6;
    float fill = clamp(body.a * Settings.y + innerGlow, 0.0, 1.0);
    vec3 rgb = bodyColor * fill;
    float alpha = fill;
    rgb = bodyColor * rim + rgb * (1.0 - rim);
    alpha = rim + alpha * (1.0 - rim);
    rgb += glowColor * halo * (1.0 - alpha);
    alpha += halo * (1.0 - alpha);
    fragColor = vec4(alpha > 0.0001 ? rgb / alpha : vec3(0.0), alpha);
}
