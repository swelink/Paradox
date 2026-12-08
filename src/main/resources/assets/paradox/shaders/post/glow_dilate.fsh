#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
uniform sampler2D ReferenceSampler;
layout(std140) uniform DilateDirection { vec4 Direction; };
layout(std140) uniform DilateConfig { vec4 Config; };
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
void main() {
    vec2 size = vec2(textureSize(InSampler, 0));
    vec2 axis = Direction.xy / size;
    float ratio = dot(Direction.xy, size / vec2(textureSize(ReferenceSampler, 0)));
    float value = texture(InSampler, texCoord).r;
    int reach = int(ceil(Config.x * ratio));
    for (int i = 1; i <= reach; i++) {
        vec2 delta = axis * float(i);
        value = max(value, max(texture(InSampler, texCoord + delta).r, texture(InSampler, texCoord - delta).r));
    }
    fragColor = vec4(value, 0.0, 0.0, 1.0);
}
