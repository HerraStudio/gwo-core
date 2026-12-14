#version 150
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
in vec2 uv;
out vec4 fragColor;

void main() {
    vec3 color = texture(Sampler0, uv).rgb;
    vec3 transmission = texture(Sampler1, uv).rgb - color;
    // The median rejects rounding in any single 8-bit color channel.
    float t = max(min(transmission.r, transmission.g),
                  min(max(transmission.r, transmission.g), transmission.b));
    fragColor = vec4(color, 1.0 - clamp(t, 0.0, 1.0));
}
