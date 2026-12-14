#version 150
in vec3 Position;
in vec3 Normal;
in vec4 Tangent;
in vec4 Joints;
in vec4 Weights;
struct Bone { mat4 transform; mat4 normal; };
layout(std140) uniform SkinPalette { Bone bones[256]; };
out vec3 SkinnedPosition;
out vec3 SkinnedNormal;
out vec4 SkinnedTangent;
void main() {
    mat4 transform = mat4(0.0);
    mat3 normal = mat3(0.0);
    float total = 0.0;
    for (int i = 0; i < 4; i++) {
        if (Weights[i] <= 0.0) continue;
        transform += bones[int(Joints[i])].transform * Weights[i];
        normal += mat3(bones[int(Joints[i])].normal) * Weights[i];
        total += Weights[i];
    }
    if (total > 0.0) {
        transform /= total;
        normal /= total;
    } else {
        transform = mat4(1.0);
        normal = mat3(1.0);
    }
    SkinnedPosition = (transform * vec4(Position, 1.0)).xyz;
    vec3 n = normal * Normal;
    SkinnedNormal = n / max(length(n), 0.000001);
    vec3 t = mat3(transform) * Tangent.xyz;
    SkinnedTangent = vec4(t / max(length(t), 0.000001), Tangent.w);
    gl_Position = vec4(SkinnedPosition, 1.0);
}
