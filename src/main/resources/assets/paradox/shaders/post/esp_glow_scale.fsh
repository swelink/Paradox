#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
float level(vec2 uv) {
    vec4 body = texture(InSampler, uv);
    if (body.a <= 0.0) return 0.0;
    ivec3 channels = ivec3(round(body.rgb * 255.0));
    return float(((channels.g & 7) << 3) | (channels.b & 7)) / 63.0;
}
void main() {
    vec2 halfTexel = 0.5 / vec2(textureSize(InSampler, 0));
    float value = max(max(level(texCoord + vec2(-halfTexel.x, -halfTexel.y)), level(texCoord + vec2(halfTexel.x, -halfTexel.y))),
            max(level(texCoord + vec2(-halfTexel.x, halfTexel.y)), level(texCoord + vec2(halfTexel.x, halfTexel.y))));
    fragColor = vec4(value, 0.0, 0.0, 1.0);
}
