#version 150
// Port of upstream shaders/core/head_marker_outline.fsh

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    float a = texture(Sampler0, texCoord0).a * vertexColor.a;
    if (a < 0.1) discard;
    fragColor = vertexColor * ColorModulator;
}
