#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};
uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

const float DISTANCE_RANGE = 4.0;
const int TAPS = 4;
const float GAMMA = 0.6;

float median(vec3 d) {
    return max(min(d.r, d.g), min(max(d.r, d.g), d.b));
}

float coverage() {
    vec2 stepX = dFdx(texCoord0);
    vec2 stepY = dFdy(texCoord0);
    vec2 unitRange = vec2(DISTANCE_RANGE) / vec2(textureSize(Sampler0, 0));
    float pixelRange = 0.5 * dot(unitRange, 1.0 / max(abs(stepX) + abs(stepY), vec2(1e-6)));
    float center = (median(textureLod(Sampler0, texCoord0, 0.0).rgb) - 0.5) * pixelRange;
    if (center > 1.0) return 1.0;
    if (center < -1.0) return 0.0;
    float sum = 0.0;
    for (int y = 0; y < TAPS; y++) {
        for (int x = 0; x < TAPS; x++) {
            vec2 offset = (vec2(x, y) + 0.5) / float(TAPS) - 0.5;
            float distance = median(textureLod(Sampler0, texCoord0 + stepX * offset.x + stepY * offset.y, 0.0).rgb) - 0.5;
            sum += clamp(distance * pixelRange * float(TAPS) + 0.5, 0.0, 1.0);
        }
    }
    return sum / float(TAPS * TAPS);
}

float perceived(float alpha, vec3 color) {
    float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
    float onDark = pow(alpha, GAMMA);
    float onLight = 1.0 - pow(1.0 - alpha, GAMMA);
    return mix(onLight, onDark, smoothstep(0.3, 0.6, luma));
}

void main() {
    fragColor = vertexColor * ColorModulator;
    fragColor.a *= perceived(coverage(), fragColor.rgb);
    if (fragColor.a <= 0.0) discard;
}
