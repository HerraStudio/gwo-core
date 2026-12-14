#version 150

uniform vec4 ScopeExitPupil;
uniform float ScopeBlackout;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 pupilRadius = max(ScopeExitPupil.zw, vec2(0.0001));
    vec2 pupilLocal = (texCoord - ScopeExitPupil.xy) / pupilRadius;
    float pupilEdge = smoothstep(0.70, 0.94, length(pupilLocal));
    float shadow = clamp(max(pupilEdge, ScopeBlackout), 0.0, 1.0);
    if (shadow <= 0.001) discard;
    fragColor = vec4(0.0, 0.0, 0.0, shadow);
}
