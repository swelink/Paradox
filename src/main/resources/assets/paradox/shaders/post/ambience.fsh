#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D CloudSampler;
layout(std140) uniform ParadoxAmbienceInverse { mat4 InverseViewProjection; };
layout(std140) uniform ParadoxAmbienceConfig { vec4 Config; vec4 Extra; };
layout(std140) uniform ParadoxAmbienceTint { vec4 Tint; vec4 Camera; vec4 Secondary; };
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
#include <paradox:ambience_view.glsl>
const float KEY_SHARPNESS = 48.0;
float upsampledCloud(float key) {
    ivec2 size = textureSize(CloudSampler, 0);
    vec2 position = texCoord * vec2(size) - 0.5;
    ivec2 base = ivec2(floor(position));
    vec2 fraction = position - vec2(base);
    float sum = 0.0;
    float total = 0.0;
    float nearest = 0.0;
    float closest = 1.0e9;
    for (int i = 0; i < 4; i++) {
        ivec2 corner = ivec2(i & 1, i >> 1);
        vec4 cloud = texelFetch(CloudSampler, clamp(base + corner, ivec2(0), size - 1), 0);
        vec2 bilinear = mix(1.0 - fraction, fraction, vec2(corner));
        float difference = abs(cloud.g - key) + (1.0 - cloud.b) * 4.0;
        float weight = bilinear.x * bilinear.y * exp(-difference * KEY_SHARPNESS);
        sum += cloud.r * weight;
        total += weight;
        if (difference < closest) {
            closest = difference;
            nearest = cloud.r;
        }
    }
    return total > 0.0001 ? sum / total : nearest;
}
void main() {
    vec4 original = texture(InSampler, texCoord);
    vec3 direction;
    float distance;
    bool sky;
    if (Extra.w > 0.5 && original.a <= 0.0 || !ambienceRay(texCoord, direction, distance, sky)) {
        fragColor = original;
        return;
    }
    float start = Config.x;
    float end = max(Config.y, start + 0.001);
    float fog = sky ? 1.0 : smoothstep(start, end, distance);
    float cloud = upsampledCloud(ambienceKey(distance, sky));
    float clouds = Extra.y;
    float amount = fog * mix(1.0, 0.45 + cloud * 0.9, clouds);
    amount += (1.0 - fog) * cloud * clouds * 0.18 * smoothstep(0.0, start, distance);
    vec3 color = mix(Tint.rgb, Secondary.rgb, cloud * 0.6) * (0.9 + cloud * 0.18);
    vec3 result = mix(original.rgb, color, clamp(amount * Extra.x, 0.0, 1.0));
    if (Extra.w > 0.5) {
        fragColor = vec4(mix(original.rgb, result, clamp(original.a * 4.0, 0.0, 1.0)), original.a);
    } else {
        fragColor = vec4(result, 1.0);
    }
}
