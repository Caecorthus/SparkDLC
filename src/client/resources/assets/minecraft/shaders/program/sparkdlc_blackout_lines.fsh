#version 150

// Blackout line vision: white depth-crease lines of the blocks near the camera, written as alpha into a private target
// that is then blended over the dark frame. The depth holds only solid and cutout terrain plus nearby block entities,
// never an entity, so no player, corpse or item becomes line art. Same edge detector as the Blind's echo pass.
// 熄灯线条视野：镜头附近方块的白色深度折线，以 alpha 写入私有目标，再混合到黑暗画面上。深度只含实心与镂空地形以及附近的
// 方块实体，从不含实体，因此玩家、尸体或物品都不会成为线稿。边缘检测与盲人回声 pass 相同。

uniform sampler2D DiffuseSampler;    // blackout_depth colour, never written / 从未写入的 blackout_depth 颜色
uniform sampler2D WorldDepthSampler; // terrain + block entity depth / 地形与方块实体深度

uniform mat4 InvProj;     // inverse projection: view-space positions, length = distance to the camera / 逆投影：视空间坐标
uniform vec2 InSize;
uniform float Radius;     // lines end here (blocks) / 线条在此距离结束（格）
uniform float FullRadius; // full brightness up to here / 此距离内为全亮
uniform float Brightness; // peak line alpha / 线条峰值 alpha

in vec2 texCoord;

out vec4 fragColor;

vec3 viewPos(vec2 uv, float depth) {
    vec4 p = InvProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// 1 - cos of the turn between the two one-sided tangents: 0 on a plane, high at creases and depth jumps.
// 两个单侧切线夹角的 1 - cos：平面上为 0，折角与深度跳变处很大。
float bend(vec3 a, vec3 c, vec3 b) {
    vec3 t0 = c - a;
    vec3 t1 = b - c;
    float l0 = length(t0);
    float l1 = length(t1);
    if (l0 < 1.0e-6 || l1 < 1.0e-6) {
        return 0.0;
    }
    return 1.0 - dot(t0 / l0, t1 / l1);
}

float edges(vec2 uv, vec3 p, float range) {
    vec2 texel = 1.0 / InSize;
    // Clamp like the sampler does, so a border neighbour is the centre pixel itself (no fake edge on the frame).
    // 与采样器一样夹取坐标，使边框处的邻居就是中心像素本身（画面边缘不会出现假线）。
    vec2 lo = texel * 0.5;
    vec2 hi = 1.0 - texel * 0.5;
    vec2 ul = clamp(uv - vec2(texel.x, 0.0), lo, hi);
    vec2 ur = clamp(uv + vec2(texel.x, 0.0), lo, hi);
    vec2 uu = clamp(uv + vec2(0.0, texel.y), lo, hi);
    vec2 ub = clamp(uv - vec2(0.0, texel.y), lo, hi);
    float dl = texture(WorldDepthSampler, ul).r;
    float dr = texture(WorldDepthSampler, ur).r;
    float du = texture(WorldDepthSampler, uu).r;
    float db = texture(WorldDepthSampler, ub).r;
    if (max(max(dl, dr), max(du, db)) >= 1.0) {
        return 1.0; // outline against the void / 与虚空交界的轮廓
    }
    float b = max(bend(viewPos(ul, dl), p, viewPos(ur, dr)), bend(viewPos(ub, db), p, viewPos(uu, du)));
    float low = 0.04 + range * 0.0015;
    return smoothstep(low, low + 0.08 + range * 0.001, b);
}

void main() {
    float line = 0.0;
    float depth = texture(WorldDepthSampler, texCoord).r;
    if (depth < 1.0) {
        vec3 p = viewPos(texCoord, depth);
        float range = length(p);
        if (range < Radius) {
            float fade = 1.0 - smoothstep(FullRadius, Radius, range);
            line = edges(texCoord, p, range) * fade * Brightness;
        }
    }
    // The input colour carries nothing; reading it keeps DiffuseSampler bound (no "could not find sampler" warning).
    // 输入颜色不携带信息；读取它只是为了让 DiffuseSampler 保持绑定（不出现“找不到采样器”的警告）。
    float keep = step(-1.0, texture(DiffuseSampler, texCoord).a);
    fragColor = vec4(1.0, 1.0, 1.0, clamp(line, 0.0, 1.0) * keep);
}
