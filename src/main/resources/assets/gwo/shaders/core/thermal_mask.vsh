#version 150
in vec3 Position;
in vec2 UV0;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 uv;
out float facing;
void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    facing = 0.7 * abs(Normal.z) + 0.3 * (0.5 + 0.5 * Normal.y);
}
