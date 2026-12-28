#version 150
in vec2 texCoord0;
in vec4 vertexColor;
uniform sampler2D Sampler0;
out vec4 fragColor;
void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    if (color.a < 0.1) discard;
    // Golden Days sprites run darker/redder than vanilla; mute saturation
    // slightly so flat drops read less red.
    float lum = dot(color.rgb, vec3(0.299, 0.587, 0.114));
    color.rgb = mix(color.rgb, vec3(lum), 0.15);
    fragColor = color;
}
