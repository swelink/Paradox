#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;
void main() {
    vec3 background = texture(Sampler0, texCoord0).rgb;
    vec3 content = (texture(Sampler2, texCoord0).rgb - texture(Sampler1, texCoord0).rgb) * vertexColor.r;
    fragColor = vec4(clamp(background + content, 0.0, 1.0), vertexColor.a);
    if (fragColor.a < 0.001) discard;
}
