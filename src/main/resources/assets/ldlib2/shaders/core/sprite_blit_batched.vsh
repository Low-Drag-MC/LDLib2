#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec4 UVBounds;
in float WrapMode;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord0;
out vec4 vertexColor;
flat out vec4 uvBounds;
flat out int wrapMode;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    texCoord0 = UV0;
    vertexColor = Color;
    uvBounds = UVBounds;
    wrapMode = int(WrapMode + 0.5);
}
