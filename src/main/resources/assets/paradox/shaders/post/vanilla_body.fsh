#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
void main() {
    vec4 body = texture(InSampler, texCoord);
    vec3 channels = body.rgb * 255.0;
    bool vanilla = all(lessThan(abs(channels - round(channels / 85.0) * 85.0), vec3(0.5)));
    fragColor = !vanilla ? vec4(0.0) : body;
}
