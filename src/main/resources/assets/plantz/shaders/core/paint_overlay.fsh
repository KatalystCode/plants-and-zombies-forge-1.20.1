#version 150

#moj_import <fog.glsl>

// Port of upstream shaders/core/paint_overlay.fsh. Sampler0 = the mob's texture (where it is solid), Sampler3 = the splats.
uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    float base = texture(Sampler0, texCoord0).a;
    if (base < 0.1) discard;
    float paint = texture(Sampler3, texCoord0).r * vertexColor.a * base;
    vec4 color = vec4(vertexColor.rgb, paint) * ColorModulator;
    color.rgb *= lightMapColor.rgb;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
