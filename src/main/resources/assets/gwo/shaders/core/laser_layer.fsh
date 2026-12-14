#version 150
uniform sampler2D Sampler0;
in vec4 vertexColor;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    // Preserve coverage, including the dim halo; no water material, lighting or alpha cutoff.
    fragColor = texture(Sampler0, texCoord) * vertexColor;
}
