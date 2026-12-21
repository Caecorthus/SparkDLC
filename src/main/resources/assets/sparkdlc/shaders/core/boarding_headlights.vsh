#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float TrainZ;

out vec2 texCoord;
out vec4 tint;
out vec3 carriagePos;
flat out vec3 eye;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord = UV0;
    tint = Color;
    // Both views are rigid. The carriage draw already includes the train's translation.
    // 两个视图都只有旋转和平移；车身的视图矩阵已包含列车位移。
    vec3 offset = vec3(0.0, 0.0, TrainZ);
    carriagePos = Position - offset;
    eye = -ModelViewMat[3].xyz * mat3(ModelViewMat) - offset;
}
