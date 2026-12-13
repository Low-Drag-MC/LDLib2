#version 330
#extension GL_ARB_separate_shader_objects : require

// Mirrors vanilla's core/text.vsh: fog and the lightmap only for the variants drawn into the world
// (see LDLibRenderPipelines#text). Every variant shares LDLibShaders#SDF_TEXT_FORMAT; UV1 carries the
// distance field tuning and is not read here.

#ifdef AFFECTED_BY_FOG_AND_LIGHT
#include <minecraft:fog.glsl>
#include <minecraft:sample_lightmap.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
#ifdef AFFECTED_BY_FOG_AND_LIGHT
layout(location = 3) in ivec2 UV2;
uniform sampler2D Sampler2;
#endif

layout(location = 0) out vec2 texCoord0;
layout(location = 1) out vec4 vertexColor;
#ifdef AFFECTED_BY_FOG_AND_LIGHT
layout(location = 2) out float sphericalVertexDistance;
layout(location = 3) out float cylindricalVertexDistance;
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    texCoord0 = UV0;
#ifdef AFFECTED_BY_FOG_AND_LIGHT
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = Color * sample_lightmap(Sampler2, UV2);
#else
    vertexColor = Color;
#endif
}
