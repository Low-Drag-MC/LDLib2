#version 150

in vec3 Position;
in vec2 LocalPos;
in vec4 FillColor;
in vec4 BorderColor;
in vec4 Radius;
in vec3 Shape;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 vLocalPos;
flat out vec4 vFillColor;
flat out vec4 vBorderColor;
flat out vec4 vRadius;
flat out vec3 vShape;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    vLocalPos = LocalPos;
    vFillColor = FillColor;
    vBorderColor = BorderColor;
    vRadius = Radius;
    vShape = Shape;
}
