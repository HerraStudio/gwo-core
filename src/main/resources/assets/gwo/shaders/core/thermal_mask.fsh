#version 150
uniform sampler2D Sampler0;
in vec2 uv;
in float facing;
out vec4 fragColor;
void main() {
    vec4 skin = texture(Sampler0, uv);
    if (skin.a < 0.1) discard;
    float luma = dot(skin.rgb, vec3(0.2126, 0.7152, 0.0722));
    // Compress skin detail into the bright band above the thermal background.
    float detail = smoothstep(0.03, 0.73, luma);
    float heat = 0.64 + 0.25 * detail + 0.10 * facing;
    fragColor = vec4(vec3(heat), 1.0);
}
