#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
layout(std140) uniform ParadoxAmbienceInverse { mat4 InverseViewProjection; };
layout(std140) uniform ParadoxAmbienceConfig { vec4 Config; vec4 Extra; };
layout(std140) uniform ParadoxAmbienceTint { vec4 Tint; vec4 Camera; vec4 Secondary; };
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
const int STEPS = 6;
#include <paradox:noise.glsl>
#include <paradox:ambience_view.glsl>
void main() {
    vec3 direction;
    float distance;
    bool sky;
    if (Extra.w > 0.5 && texture(InSampler, texCoord).a <= 0.0 || !ambienceRay(texCoord, direction, distance, sky)) {
        fragColor = vec4(0.0);
        return;
    }
    float start = Config.x;
    float end = max(Config.y, start + 0.001);
    float marchEnd = min(distance, end * 1.6);
    float marchStart = min(start * 0.5, marchEnd);
    float time = Extra.z;
    vec3 drift = vec3(time * 0.035, time * 0.012, time * 0.022);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float density = 0.0;
    for (int i = 0; i < STEPS; i++) {
        float t = mix(marchStart, marchEnd, (float(i) + jitter) / float(STEPS));
        density += fbm((Camera.xyz + direction * t) * 0.045 + drift);
    }
    fragColor = vec4(smoothstep(0.3, 0.8, density / float(STEPS)), ambienceKey(distance, sky), 1.0, 1.0);
}
