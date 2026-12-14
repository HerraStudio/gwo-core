#version 150
#define MAX_LIGHTS 8
uniform sampler2D DepthSampler;
uniform sampler2D SceneSampler;
uniform sampler2D HandDepthSampler;
uniform int UseHandMask;
uniform sampler2D BlockShadowSampler;
uniform int UseBlockShadow[MAX_LIGHTS];
uniform vec3 ShadowPosition[MAX_LIGHTS], ShadowForward[MAX_LIGHTS], ShadowRight[MAX_LIGHTS], ShadowUp[MAX_LIGHTS];
uniform float ShadowTangent[MAX_LIGHTS];
uniform sampler2D MaterialSampler, MaterialDepthSampler;
uniform int UseMaterial;
uniform int LightCount;
uniform int ShadowSamples;
uniform mat4 InverseProjection;
uniform mat4 Projection;
uniform vec3 LightPosition[MAX_LIGHTS];
uniform vec3 LightDirection[MAX_LIGHTS];
uniform float Range[MAX_LIGHTS];
uniform float Intensity[MAX_LIGHTS];
uniform vec2 ConeCos[MAX_LIGHTS];
uniform vec3 LightColor[MAX_LIGHTS];
uniform vec3 LightShape[MAX_LIGHTS]; // hotspot, edge exponent, distance attenuation
in vec2 texCoord;
out vec4 fragColor;
vec3 viewPosition(vec2 uv,float depth) {
    vec4 p=InverseProjection*vec4(uv*2.0-1.0,depth*2.0-1.0,1.0);
    return p.xyz/p.w;
}
vec3 surfaceNormal(vec3 p) {
    vec2 texel=1.0/vec2(textureSize(DepthSampler,0));
    vec2 left=texCoord-vec2(texel.x,0.0),right=texCoord+vec2(texel.x,0.0);
    vec2 down=texCoord-vec2(0.0,texel.y),up=texCoord+vec2(0.0,texel.y);
    vec3 l=viewPosition(left,texture(DepthSampler,left).r);
    vec3 r=viewPosition(right,texture(DepthSampler,right).r);
    vec3 d=viewPosition(down,texture(DepthSampler,down).r);
    vec3 u=viewPosition(up,texture(DepthSampler,up).r);
    vec3 dx=abs(l.z-p.z)<abs(r.z-p.z)?p-l:r-p;
    vec3 dy=abs(d.z-p.z)<abs(u.z-p.z)?p-d:u-p;
    vec3 n=cross(dx,dy);
    return dot(n,n)>0.00000001?normalize(n):vec3(0.0,0.0,1.0);
}
float visibility(vec3 start,vec3 end) {
    int steps=clamp(ShadowSamples,8,24);
    for(int i=1;i<=24;i++) {
        if(i>steps) break;
        vec3 q=mix(start,end,float(i)/float(steps+1));
        vec4 clip=Projection*vec4(q,1.0);
        if(clip.w<=0.0) continue;
        vec2 uv=clip.xy/clip.w*0.5+0.5;
        if(any(lessThan(uv,vec2(0.0))) || any(greaterThan(uv,vec2(1.0)))) continue;
        float z=texture(DepthSampler,uv).r;
        if(z>=0.999999 || z<=0.0) continue;
        float gap=-q.z+viewPosition(uv,z).z;
        float thickness=clamp(0.12+0.02*abs(q.z),0.12,0.4);
        if(gap>0.035 && gap<thickness) return 0.0;
    }
    return 1.0;
}
float receiverDistance(int light,ivec2 tap,ivec2 dimensions,vec3 delta,vec3 normal) {
    vec2 plane=vec2(tap)/vec2(dimensions-ivec2(1))*2.0-1.0;
    vec3 ray=normalize(ShadowForward[light]+ShadowTangent[light]*(
                      plane.x*ShadowRight[light]+plane.y*ShadowUp[light]));
    float denominator=dot(normal,ray);
    float distance=length(delta);
    if(abs(denominator)<0.025) return distance;
    float intersection=dot(normal,delta)/denominator;
    return intersection>0.0?intersection:distance;
}
float blockVisibility(int light,vec3 p,vec3 normal) {
    if(UseBlockShadow[light]==0) return 1.0;
    vec3 delta=p-ShadowPosition[light];
    float forward=dot(delta,ShadowForward[light]);
    if(forward<=0.0) return 0.0;
    vec2 uv=vec2(dot(delta,ShadowRight[light]),dot(delta,ShadowUp[light]))/(forward*ShadowTangent[light])*0.5+0.5;
    // No unchecked illumination outside a cached cone after a fast weapon rotation.
    if(any(lessThan(uv,vec2(0)))||any(greaterThan(uv,vec2(1)))) return 0.0;
    ivec2 size=textureSize(BlockShadowSampler,0);
    int tile=size.y/8;
    vec2 grid=uv*vec2(size.x-1,tile-1);
    ivec2 low=ivec2(floor(grid));
    ivec2 high=min(low+ivec2(1),ivec2(size.x-1,tile-1));
    vec2 weight=fract(grid);
    int row=light*tile;
    vec4 hit=vec4(texelFetch(BlockShadowSampler,ivec2(low.x,row+low.y),0).r,
                  texelFetch(BlockShadowSampler,ivec2(high.x,row+low.y),0).r,
                  texelFetch(BlockShadowSampler,ivec2(low.x,row+high.y),0).r,
                  texelFetch(BlockShadowSampler,ivec2(high.x,row+high.y),0).r);
    // Each ray hits a different point on a slanted receiver. Compare against that point's
    // tangent-plane distance, not the center pixel distance (which creates grid-shaped acne).
    ivec2 dimensions=ivec2(size.x,tile);
    vec4 receiver=vec4(receiverDistance(light,low,dimensions,delta,normal),
                       receiverDistance(light,ivec2(high.x,low.y),dimensions,delta,normal),
                       receiverDistance(light,ivec2(low.x,high.y),dimensions,delta,normal),
                       receiverDistance(light,high,dimensions,delta,normal));
    vec4 visible=vec4(1.0)-smoothstep(hit+vec4(0.05),hit+vec4(0.10)+receiver*0.004,receiver);
    visible=mix(visible,vec4(1.0),step(vec4(Range[light]-0.001),hit));
    return mix(mix(visible.x,visible.y,weight.x),mix(visible.z,visible.w,weight.x),weight.y);
}
void main() {
    float depth=texture(DepthSampler,texCoord).r;
    if(depth>=0.999999 || depth<=0.0) discard;
    bool hand=UseHandMask!=0 && texture(HandDepthSampler,texCoord).r<depth-0.0001;
    // The final image's hand has a different projection and no world albedo.
    // Mask all lights there, rather than mistakenly lighting the wall behind it.
    if(hand) discard;
    vec3 p=viewPosition(texCoord,depth), normal=surfaceNormal(p), energy=vec3(0.0);
    for(int j=0;j<MAX_LIGHTS;j++) {
        if(j>=LightCount) break;
        vec3 delta=p-LightPosition[j]; float distance=length(delta);
        if(distance<0.12 || distance>=Range[j] || Intensity[j]<=0.0) continue;
        float cosine=dot(delta/distance,LightDirection[j]);
        float cone=pow(smoothstep(ConeCos[j].x,ConeCos[j].y,cosine),LightShape[j].y);
        if(cone<0.001) continue;
        float blockShadow=blockVisibility(j,p,normal);
        if(blockShadow<0.001) continue;
        float center=smoothstep(ConeCos[j].y,1.0,cosine);
        float diffuse=0.25+0.75*abs(dot(normal,-delta/distance));
        float falloff=(1.0-smoothstep(Range[j]*0.65,Range[j],distance))/(1.0+LightShape[j].z*distance*distance);
        energy+=LightColor[j]*Intensity[j]*cone*(1.0+LightShape[j].x*center)*falloff*diffuse*blockShadow*visibility(LightPosition[j],p);
    }
    vec3 scene=max(texture(SceneSampler,texCoord).rgb,vec3(0.0));
    // Preserve the pre-upgrade scene-color additive response.
    float luminance=dot(scene,vec3(0.2126,0.7152,0.0722));
    vec3 albedo=scene*(1.0+12.0/(1.0+64.0*luminance));
    vec3 contribution=albedo*energy;
    if(UseMaterial!=0) {
        float materialDepth=texture(MaterialDepthSampler,texCoord).r;
        // Later transparent/hand surfaces must not borrow the opaque material behind them.
        float separation=abs(viewPosition(texCoord,materialDepth).z-p.z);
        if(materialDepth>0.0 && materialDepth<0.999999 && separation<0.025) {
            vec3 material=clamp(texture(MaterialSampler,texCoord).rgb,0.0,1.0);
            // Restore textured light only in dark areas. No gray floor, and no global image change.
            vec3 textured=material*(vec3(1.0)-exp(-max(energy,vec3(0.0))));
            float dark=1.0-smoothstep(0.02,0.16,luminance);
            contribution=mix(contribution,max(contribution,textured),dark);
        }
    }
    fragColor=vec4(contribution,0.0);
}
