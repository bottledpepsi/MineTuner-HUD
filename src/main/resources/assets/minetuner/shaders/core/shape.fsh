#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

layout(location = 0) in vec2 shapeCoord;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

// shapeCoord has length 1 on the shape's edge; fwidth gives that length's change per pixel.
void main() {
    float distance = length(shapeCoord);
    float coverage = clamp((1.0 - distance) / max(fwidth(distance), 0.0001) + 0.5, 0.0, 1.0);
    vec4 color = vertexColor * ColorModulator;
    fragColor = vec4(color.rgb, color.a * coverage);
}
