#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

#ifndef PX_RANGE
#define PX_RANGE 10
#endif

float median3(float r, float g, float b) {
    return max(min(r, g), min(max(r, g), b));
}

float coverageAt(vec2 uv, float screenPxRange) {
    vec3 sampleRgb = texture(Sampler0, uv).rgb;
    float distance = median3(sampleRgb.r, sampleRgb.g, sampleRgb.b);
    return clamp(screenPxRange * (distance - 0.5) + 0.5, 0.0, 1.0);
}

void main() {
    vec4 texel = texture(Sampler0, texCoord);
    float msdfDistance = median3(texel.r, texel.g, texel.b);

    vec2 unitRange = vec2(float(PX_RANGE)) / vec2(textureSize(Sampler0, 0));
    vec2 uvDerivative = max(fwidth(texCoord), vec2(0.000001));
    vec2 screenTexSize = vec2(1.0) / uvDerivative;
    float screenPxRange = max(0.5 * dot(unitRange, screenTexSize), 1.0);

    float mtsdfSmallText = 0.0;
#ifdef IS_MTSDF
    mtsdfSmallText = 1.0 - smoothstep(1.75, 2.75, screenPxRange);
#endif
#ifdef IS_ICON_ATLAS
    mtsdfSmallText = 0.0;
#endif

    float sd = mix(msdfDistance, texel.a, mtsdfSmallText);
    float screenPxDistance = screenPxRange * (sd - 0.5);
    float regularCoverage = clamp(screenPxDistance + 0.5, 0.0, 1.0);
    float smallCoverage = smoothstep(-0.65, 0.65, screenPxDistance);
    float opacity = mix(regularCoverage, smallCoverage, mtsdfSmallText);

#ifdef IS_ICON_ATLAS
    vec2 quarterPixel = fwidth(texCoord) * 0.24;
    float resolved = regularCoverage * 0.40;
    resolved += coverageAt(texCoord + vec2(-quarterPixel.x, -quarterPixel.y), screenPxRange) * 0.15;
    resolved += coverageAt(texCoord + vec2( quarterPixel.x, -quarterPixel.y), screenPxRange) * 0.15;
    resolved += coverageAt(texCoord + vec2(-quarterPixel.x,  quarterPixel.y), screenPxRange) * 0.15;
    resolved += coverageAt(texCoord + vec2( quarterPixel.x,  quarterPixel.y), screenPxRange) * 0.15;
    float minified = 1.0 - smoothstep(1.55, 2.8, screenPxRange);
    opacity = mix(regularCoverage, resolved, minified);
#endif

    if (opacity < 0.001) discard;
    fragColor = vec4(vertexColor.rgb, vertexColor.a * opacity) * ColorModulator;
}
