#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
uniform sampler2D MaskSampler;
layout(std140) uniform FireConfig { vec4 Settings; };
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
#include <paradox:noise.glsl>
const int STEPS = 14;
const float HEIGHT = 0.16;
vec3 flame(float heat) {
    vec3 color = mix(vec3(0.55, 0.04, 0.0), vec3(1.0, 0.32, 0.02), smoothstep(0.0, 0.45, heat));
    color = mix(color, vec3(1.0, 0.78, 0.18), smoothstep(0.4, 0.8, heat));
    return mix(color, vec3(1.0, 0.97, 0.85), smoothstep(0.8, 1.0, heat));
}
void main() {
    vec2 size = vec2(textureSize(MaskSampler, 0));
    vec2 p = vec2(texCoord.x * size.x / size.y, texCoord.y);
    float time = Settings.x;
    float sway = (fbm(vec3(p * vec2(9.0, 5.0) - vec2(0.0, time * 1.8), time * 0.35)) - 0.5) * 0.06;
    float heat = 0.0;
    for (int i = 0; i < STEPS; i++) {
        float rise = (float(i) + 0.5) / float(STEPS);
        float source = texture(MaskSampler, texCoord - vec2(sway * rise, rise * HEIGHT)).a;
        heat = max(heat, source * (1.0 - rise));
    }
    float tongues = fbm(vec3(p * vec2(14.0, 7.0) - vec2(0.0, time * 3.2), time * 0.6));
    heat = clamp(heat * (0.55 + tongues * 1.1) - (1.0 - heat) * 0.25, 0.0, 1.0);
    vec4 base = texture(InSampler, texCoord);
    float body = texture(MaskSampler, texCoord).a;
    float fire = heat * (1.0 - body * 0.6);
    vec3 rgb = base.rgb * base.a + flame(heat) * fire * (1.0 - base.a);
    float alpha = base.a + fire * (1.0 - base.a);
    fragColor = vec4(alpha > 0.0001 ? rgb / alpha : vec3(0.0), alpha);
}
