#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

struct GwoBoneData {
    mat4 Transform;
    mat4 NormalLightVisible;
};

layout (std140) uniform GwoBoneUBO {
    GwoBoneData bones[256];
};

uniform int GwoUseSkinning;
in vec4 GwoSkinJoints;
in vec4 GwoSkinWeights;
GwoBoneData gwoWeightedBone() {
    GwoBoneData result;
    result.Transform = mat4(0.0);
    result.NormalLightVisible = mat4(0.0);
    float total = 0.0;
    float visible = 1.0;
    for (int i = 0; i < 4; ++i) {
        float weight = GwoSkinWeights[i];
        if (weight <= 0.0) continue;
        GwoBoneData joint = bones[int(GwoSkinJoints[i])];
        result.Transform += joint.Transform * weight;
        result.NormalLightVisible += joint.NormalLightVisible * weight;
        visible *= step(0.5, joint.NormalLightVisible[3][2]);
        total += weight;
    }
    result.Transform /= max(total, 0.000001);
    result.NormalLightVisible /= max(total, 0.000001);
    result.NormalLightVisible[3][2] = visible;
    return result;
}
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 GwoWeaponRoot;
uniform int GwoUseWeaponRoot;
uniform int GwoBoneBase;
uniform int GwoUseInstanceBoneSlot;
uniform int FogShape;
uniform sampler2D Sampler2;

uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform vec3 MuzzleFlashPosition;
uniform float MuzzleFlashIntensity;
uniform float MuzzleFlashRadius;

out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec2 texCoord0;
out vec3 fragPosition;
out vec3 surfaceNormal;
out vec3 muzzleLightContribution;

void main() {
    int boneId = (GwoUseInstanceBoneSlot == 1 ? gl_InstanceID : UV1.x) + GwoBoneBase;
    GwoBoneData bone = bones[boneId];
    if (GwoUseSkinning == 1) bone = gwoWeightedBone();
    bool visible = bone.NormalLightVisible[3][2] > 0.5;
    if (!visible) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        vertexDistance = 0.0;
        vertexColor = vec4(0.0);
        lightMapColor = vec4(0.0);
        texCoord0 = UV0;
        fragPosition = vec3(0.0);
        surfaceNormal = vec3(0.0);
        muzzleLightContribution = vec3(0.0);
        return;
    }

    mat4 weaponRoot = GwoUseWeaponRoot == 1 ? GwoWeaponRoot : mat4(1.0);
    vec4 transformedPos = weaponRoot * bone.Transform * vec4(Position, 1.0);
    vec3 transformedNormal = normalize(mat3(weaponRoot) * mat3(bone.NormalLightVisible) * Normal);
    ivec2 light = ivec2(bone.NormalLightVisible[3][0], bone.NormalLightVisible[3][1]);

    gl_Position = ProjMat * ModelViewMat * transformedPos;
    vertexDistance = fog_distance(transformedPos.xyz, FogShape);
    vertexColor = Color;
    lightMapColor = minecraft_sample_lightmap(Sampler2, light);
    texCoord0 = UV0;
    fragPosition = transformedPos.xyz;
    surfaceNormal = transformedNormal;

    vec3 lightVector = MuzzleFlashPosition - transformedPos.xyz;
    float distance = length(lightVector);
    vec3 lightDir = normalize(lightVector);
    float attenuation = 1.0 - smoothstep(0.0, MuzzleFlashRadius, distance);
    attenuation *= MuzzleFlashIntensity;
    float diffuse = max(0.0, dot(transformedNormal, lightDir));
    muzzleLightContribution = vec3(1.0, 0.8, 0.5) * diffuse * attenuation;
}
