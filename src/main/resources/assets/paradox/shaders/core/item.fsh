#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform DynamicTransforms { mat4 ModelViewMat; mat4 TextureMat; vec4 ColorModulator; vec3 ModelOffset; };
uniform sampler2D Sampler0;
layout(location=0) in vec2 texCoord0;
layout(location=1) in vec4 vertexColor;
layout(location=0) out vec4 fragColor;

const float MAX_TAPS = 12.0;

void main() {
    vec2 stepX = dFdx(texCoord0);
    vec2 stepY = dFdy(texCoord0);
    vec2 atlasSize = vec2(textureSize(Sampler0, 0));
    float footprint = max(length(stepX * atlasSize), length(stepY * atlasSize));
    int taps = int(clamp(ceil(footprint - 0.01), 1.0, MAX_TAPS));
    vec4 sum = vec4(0.0);
    for (int y = 0; y < taps; y++) {
        for (int x = 0; x < taps; x++) {
            vec2 offset = (vec2(x, y) + 0.5) / float(taps) - 0.5;
            sum += textureLod(Sampler0, texCoord0 + stepX * offset.x + stepY * offset.y, 0.0);
        }
    }
    fragColor = sum / float(taps * taps) * vertexColor * ColorModulator;
    if (fragColor.a <= 0.0) discard;
}
