#version 150

uniform sampler2D MuzzleLightContributionSampler;
in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 contribution = texture(MuzzleLightContributionSampler, texCoord);
    fragColor = vec4(vec3(1.0, 0.8, 0.5) * contribution.r + contribution.gba, 1.0);
}
