#version 150

uniform sampler2D MainDepth;
uniform sampler2D TranslucentDepth;
uniform sampler2D ItemDepth;
uniform sampler2D ParticlesDepth;
uniform sampler2D CloudsDepth;
uniform sampler2D WeatherDepth;

in vec2 texCoord;
out vec4 fragColor;

float unpackDepth(vec3 p) {
    float d = p.x;
    d += p.y * 0.00392156862745;
    d += p.z * 0.0000152590218967;
    return d;
}

vec3 packDepth(float depth) {
    vec3 enc = vec3(1.0, 255.0, 65025.0) * depth;
    enc = fract(enc);
    enc -= enc.yzz * vec3(1.0 / 255.0, 1.0 / 255.0, 0.0);
    return enc;
}

float depthAt(sampler2D sampler, vec2 uv) {
    return texture(sampler, uv).r;
}

void main() {
    float depth = depthAt(MainDepth, texCoord);
    depth = min(depth, depthAt(TranslucentDepth, texCoord));
    depth = min(depth, depthAt(ItemDepth, texCoord));
    depth = min(depth, depthAt(ParticlesDepth, texCoord));
    depth = min(depth, depthAt(CloudsDepth, texCoord));
    depth = min(depth, depthAt(WeatherDepth, texCoord));
    if (depth <= 0.0) {
        discard;
    }
    fragColor = vec4(packDepth(depth), 1.0);
}
