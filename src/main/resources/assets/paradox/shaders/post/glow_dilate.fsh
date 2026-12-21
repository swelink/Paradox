#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
uniform sampler2D ReferenceSampler;
layout(std140) uniform DilateDirection { vec4 Direction; };
layout(std140) uniform DilateConfig { vec4 Config; };
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
const float DISTANCE_SCALE = 64.0;
vec4 nearestInRow(vec2 axis, int reach) {
    float level = texture(InSampler, texCoord).r;
    if (level > 0.0) return vec4(level, 0.0, 0.0, 1.0);
    for (int i = 1; i <= reach; i++) {
        vec2 delta = axis * float(i);
        level = max(texture(InSampler, texCoord + delta).r, texture(InSampler, texCoord - delta).r);
        if (level > 0.0) return vec4(level, float(i) / DISTANCE_SCALE, 0.0, 1.0);
    }
    return vec4(0.0, 1.0, 0.0, 1.0);
}
vec4 nearestInColumn(vec2 axis, int reach) {
    float best = 1e9;
    float level = 0.0;
    for (int i = -reach; i <= reach; i++) {
        vec4 sampleValue = texture(InSampler, texCoord + axis * float(i));
        if (sampleValue.g >= 1.0 || sampleValue.r <= 0.0) continue;
        float across = sampleValue.g * DISTANCE_SCALE;
        float distance = across * across + float(i * i);
        if (distance < best) {
            best = distance;
            level = sampleValue.r;
        }
    }
    return vec4(level, 0.0, 0.0, 1.0);
}
void main() {
    vec2 size = vec2(textureSize(InSampler, 0));
    vec2 axis = Direction.xy / size;
    float ratio = dot(Direction.xy, size / vec2(textureSize(ReferenceSampler, 0)));
    int reach = min(int(ceil(Config.x * ratio)), int(DISTANCE_SCALE) - 1);
    fragColor = Direction.y > 0.5 ? nearestInColumn(axis, reach) : nearestInRow(axis, reach);
}
