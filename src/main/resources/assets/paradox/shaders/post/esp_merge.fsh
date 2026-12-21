#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D EspSampler;
uniform sampler2D VanillaSampler;
uniform sampler2D VanillaBodySampler;
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
void main() {
    vec4 esp = texture(EspSampler, texCoord);
    vec4 vanilla = texture(VanillaSampler, texCoord);
    esp.a *= 1.0 - texture(VanillaBodySampler, texCoord).a;
    float alpha = esp.a + vanilla.a * (1.0 - esp.a);
    vec3 rgb = esp.rgb * esp.a + vanilla.rgb * vanilla.a * (1.0 - esp.a);
    fragColor = vec4(alpha > 0.0001 ? rgb / alpha : vec3(0.0), alpha);
}
