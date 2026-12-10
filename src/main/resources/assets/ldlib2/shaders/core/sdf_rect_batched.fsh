#version 150

// Same math as sdf_rect.fsh, with the per-rect parameters coming from flat vertex attributes instead of
// uniforms so many rects can share one draw call. vShape is (halfWidth, halfHeight, border).

in vec2 vLocalPos;
flat in vec4 vFillColor;
flat in vec4 vBorderColor;
flat in vec4 vRadius;
flat in vec3 vShape;

out vec4 fragColor;

float pickCornerRadius(vec2 p, vec4 r){
    if (p.x >= 0.0 && p.y >= 0.0) return r.y;
    if (p.x >= 0.0 && p.y <  0.0) return r.z;
    if (p.x <  0.0 && p.y <  0.0) return r.w;
    return r.x;
}

float sdRRect(vec2 p, vec2 halfSize, vec4 r){
    float rc = pickCornerRadius(p, r);
    vec2 q = abs(p) - (halfSize - vec2(rc));
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - rc;
}

void main(){
    vec2 p = vLocalPos;
    vec2 halfSize = vShape.xy;
    float border = vShape.z;

    float dOuter = sdRRect(p, halfSize, vRadius);

    vec2 innerHalf = max(halfSize - vec2(border), 0.0);
    vec4 innerRad  = max(vRadius  - vec4(border), 0.0);
    float dInner = sdRRect(p, innerHalf, innerRad);

    float aaO = max(fwidth(dOuter), 1e-3);
    float aaI = max(fwidth(dInner), 1e-3);

    float covOuter = 1.0 - smoothstep(-0.5 * aaO, 0.5 * aaO, dOuter);
    float fillA    = 1.0 - smoothstep(-0.5 * aaI, 0.5 * aaI, dInner);
    float borderA  = clamp(covOuter - fillA, 0.0, 1.0);

    vec4 fillPM   = vec4(vFillColor.rgb   * vFillColor.a,   vFillColor.a);
    vec4 borderPM = vec4(vBorderColor.rgb * vBorderColor.a, vBorderColor.a);

    fragColor = fillPM * fillA + borderPM * borderA;
}
