#version 150
uniform sampler2D Sampler0; // world color, before hand rendering
uniform sampler2D Sampler1; // visible world depth
uniform sampler2D Sampler2; // heat mask
uniform sampler2D Sampler3; // heat surface depth
uniform sampler2D Sampler4; // depth before the opaque weapon pass
uniform sampler2D Sampler5; // depth after the opaque weapon pass
uniform vec4 HandDepthRegion; // hand viewport size and lens rectangle origin, in pixels
uniform vec4 ColorModulator;
in vec2 uv;
out vec4 fragColor;
void main() {
    if (HandDepthRegion.x > 0.0) {
        ivec2 pixel = ivec2(uv * HandDepthRegion.xy) - ivec2(HandDepthRegion.zw);
        pixel = clamp(pixel, ivec2(0), textureSize(Sampler4, 0) - 1);
        if (texelFetch(Sampler4, pixel, 0).r != texelFetch(Sampler5, pixel, 0).r) discard;
    }
    vec3 world = texture(Sampler0, uv).rgb;
    float luma = dot(world, vec3(0.2126, 0.7152, 0.0722));
    float cold = 0.10 + 0.48 * luma;
    vec4 body = texture(Sampler2, uv);
    float worldDepth = texture(Sampler1, uv).r;
    float bodyDepth = texture(Sampler3, uv).r;
    // Subpixel rounding allowance for independently rasterized copies of the same surface.
    float visible = body.a * step(bodyDepth, worldDepth + 0.00000012);
    fragColor = vec4(vec3(mix(cold, body.r, visible)), ColorModulator.a);
}
