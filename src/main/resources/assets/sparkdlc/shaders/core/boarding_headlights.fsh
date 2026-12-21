#version 150

uniform sampler2D Sampler0;
in vec2 texCoord;
in vec4 tint;
in vec3 carriagePos;
flat in vec3 eye;
out vec4 fragColor;

// The lenses in platform.nbt face -Z. Aim down at the rails, not at the camera.
// platform.nbt 的两盏车灯朝 -Z，略向下照向轨道，不朝镜头。
vec3 beamSpace(vec3 p) {
    float forward = 2.0 - p.z;
    return vec3(p.x, p.y - 4.5 + 0.18 * forward, forward);
}

float cone(vec3 p, float spread) {
    vec2 radius = vec2(0.38) + max(p.z, 0.0) * spread * vec2(1.0, 0.76);
    vec2 r = p.xy / radius;
    float edge = max(1.0 - dot(r, r), 0.0);
    return edge * edge * smoothstep(0.0, 0.24, p.z) * (1.0 - smoothstep(6.0, 19.0, p.z));
}

vec2 headlight(vec3 surface, vec3 ray, float lampX) {
    surface.x -= lampX;
    // Closest point on the visible ray segment: foreground surfaces cut off the haze.
    // 只在可见表面与镜头之间找最靠近光轴的位置，前景会挡住后方的光雾。
    float t = clamp(-dot(surface.xy, ray.xy) / max(dot(ray.xy, ray.xy), 0.0001), 0.0, 1.0);
    vec3 closest = surface + t * ray;
    float haze = cone(closest, 0.17) / (1.0 + 0.09 * max(closest.z, 0.0));
    return vec2(cone(surface, 0.46), haze);
}

void main() {
    vec4 albedo = texture(Sampler0, texCoord);
    fragColor = albedo * tint;
    if (fragColor.a == 0.0) discard;
    vec3 surface = beamSpace(carriagePos);
    vec3 ray = beamSpace(eye) - surface;
    vec2 light = headlight(surface, ray, 3.5) + headlight(surface, ray, 9.5);
    vec3 reflected = (0.08 + albedo.rgb) * light.x;
    float haze = 0.32 * light.y;
    fragColor.rgb += vec3(1.0, 0.91, 0.69) * (reflected + haze);
}
