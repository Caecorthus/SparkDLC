#version 150

// The Blind, final pass: black with two kinds of white depth-edge line art. The map lines come from the map depth
// (terrain and block entities, captured before any entity), dim everywhere and lifted inside echoes, so no entity ever
// adds a map line. The echo lines come from the full world depth only where a sound sphere or a perceived body reveals
// it, fading with the reveal as they always did. Plus identity-free ripples and distance-blurred silhouettes for
// perceived bodies behind walls. No line is drawn outside Wathe's play area. Colour input is never read, so sky, fog, particles, outlines and every earlier filter
// are consumed.
// 盲人最终步骤：黑底上画出两种白色深度边缘线稿。地图线条来自地图深度（地形与方块实体，在任何实体之前捕获），各处为暗线、
// 回声内提亮，因此任何实体都不会产生地图线条。回声线条只在声波球或被感知身体显出的地方取自完整世界深度，并像以往一样随显出
// 程度淡出。墙后的被感知身体另画无身份的涟漪与随距离模糊的人形轮廓。Wathe 游戏区域外不画任何线条。从不读取颜色，因此天空、雾、粒子、描边以及之前的所有
// 滤镜都会被吞掉。

uniform sampler2D DiffuseSampler;    // blind_mask: r = hidden body coverage, g = distance / 64 / 被遮挡身体遮罩
uniform sampler2D WorldDepthSampler; // world depth copied before particles, glass included / 粒子之前拷贝的世界深度（含玻璃）
uniform sampler2D MapDepthSampler;   // blind_map depth: solid and cutout terrain plus block entities / 地形与方块实体
uniform sampler2D SilBlurSampler;    // blind_blur_b: distance-blurred hidden bodies / 随距离模糊后的遮挡身体
uniform sampler2D SilDepthSampler;   // blind_sil depth: perceived bodies only, own depth test / 仅被感知身体的深度

uniform mat4 InvViewProj; // inverse(projection * view rotation): camera-relative positions / 相机相对坐标
uniform vec2 InSize;
uniform float PulseCount;
uniform float PulseData[128];  // 16 x {x, y, z, radius, age s, duration s, expand s, kind}, camera-relative
uniform float PlayerCount;
uniform float PlayerData[64];  // 16 x {x, y, z, strength}: perceived body centres, camera-relative
uniform float PlayerHidden[16]; // 0..1 per body: its centre is behind a block (CPU line of sight) / 身体中心被方块挡住的程度
uniform float BlurRange;       // 0 = the blur passes were skipped this frame / 0 表示本帧跳过了模糊 pass
uniform float EchoTime;        // seconds, wraps / 秒，循环
uniform vec3 LineAreaMin;      // camera-relative play area (widened), see inLineArea / 相机相对的游戏区域（已加宽）
uniform vec3 LineAreaMax;
uniform float LineAreaOn;      // 0 = no play area: lines everywhere / 0 表示没有游戏区域：各处都画线

in vec2 texCoord;

out vec4 fragColor;

const int MAX_PULSES = 16;
const int PULSE_STRIDE = 8;
const int MAX_PLAYERS = 16;
const int PLAYER_STRIDE = 4;
const float PLAYER_REVEAL_RADIUS = 1.3;
const float RIPPLE_PERIOD = 0.9;
// Playtest 2026-10-18: the sweeping wave fronts and body ripples were bright enough to hide the line art, so they are
// dim and thin decoration now; the depth-edge lines stay at full white.
// 2026-10-18 试玩：扫过的声波前沿与身体涟漪亮到会挡住线稿，现改为暗而细的点缀；深度边缘线条仍为全白。
const float WAVE_BRIGHTNESS = 0.12;
const float WAVE_SHARPNESS = 12.0;
const float RIPPLE_BRIGHTNESS = 0.4;
// Owner 2026-12-02: the map's line art shows everywhere at this level so new players learn the map; an echo lifts its
// area towards full white, so sounds still read on top of it.
// 所有者 2026-12-02：地图线稿在各处以此亮度显示，方便新玩家认路；回声把其范围提亮到接近全白，声音仍清晰可辨。
const float MAP_BRIGHTNESS = 0.5;
// How much nearer than the map the world depth must be before something (a revealed entity, a perceived body,
// translucent terrain) counts as standing in front of it. / 世界深度比地图近多少才算有东西（被显出的实体、被感知身体、
// 半透明地形）挡在地图前方。
const float COVER_SLACK = 0.05;

vec3 viewPos(vec2 uv, float depth) {
    vec4 p = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// The line art's depth: the captured world plus the perceived bodies' own silhouette depth. A client mod can keep a
// body out of the captured world (Iris, even with shaders off, defers every entity draw until after the capture), and
// then a body in plain view had no edges at all while it still showed as a silhouette behind walls (playtest
// 2026-10-18). A body behind a wall is farther than the wall, so the min keeps the wall there.
// 线稿使用的深度：捕获的世界深度与被感知身体自身轮廓深度的较小值。客户端模组可能让身体不进入捕获的世界深度（Iris 即使关闭
// 光影也会把所有实体推迟到捕获之后才绘制），此时视线内的身体完全没有边线，墙后却仍显示轮廓（2026-10-18 试玩）。
// 墙后的身体比墙更远，因此取较小值时那里仍是墙。
float sceneDepth(vec2 uv) {
    float world = texture(WorldDepthSampler, uv).r;
    return PlayerCount > 0.5 ? min(world, texture(SilDepthSampler, uv).r) : world;
}

// Owner 2026-12-07: no line outside the play area, so the scenery passing a train's windows never shows; glass stays
// see-through inside it. 1 inside the (widened) area or when there is none, else 0.
// 所有者 2026-12-07：游戏区域外不画任何线条，因此列车窗外经过的远景不会显示；区域内的玻璃仍可透视。位于（加宽后的）区域内
// 或没有区域时为 1，否则为 0。
float inLineArea(vec3 p) {
    if (LineAreaOn < 0.5) {
        return 1.0;
    }
    return all(greaterThanEqual(p, LineAreaMin)) && all(lessThanEqual(p, LineAreaMax)) ? 1.0 : 0.0;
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

// One edge tap: the map depth, or the full scene depth (world plus perceived bodies).
// 一次边缘采样：地图深度，或完整场景深度（世界加被感知身体）。
float tapDepth(vec2 uv, bool map) {
    return map ? texture(MapDepthSampler, uv).r : sceneDepth(uv);
}

// area: 1 when the centre or any of its four taps lies in the play area (inLineArea). A depth jump puts its line on
// the far pixel, so a window's back edge, whose far side is outside the area, keeps its line.
// area：中心或其四个采样点任一位于游戏区域内时为 1（inLineArea）。深度跳变的线落在较远的像素上，因此远侧位于区域外的
// 窗洞后沿仍保留线条。
float edges(vec2 uv, vec3 p, float range, bool map, out float area) {
    vec2 texel = 1.0 / InSize;
    // Clamp like the sampler does, so a border neighbour is the centre pixel itself (no fake edge on the frame).
    // 与采样器一样夹取坐标，使边框处的邻居就是中心像素本身（画面边缘不会出现假线）。
    vec2 lo = texel * 0.5;
    vec2 hi = 1.0 - texel * 0.5;
    vec2 ul = clamp(uv - vec2(texel.x, 0.0), lo, hi);
    vec2 ur = clamp(uv + vec2(texel.x, 0.0), lo, hi);
    vec2 uu = clamp(uv + vec2(0.0, texel.y), lo, hi);
    vec2 ub = clamp(uv - vec2(0.0, texel.y), lo, hi);
    float dl = tapDepth(ul, map);
    float dr = tapDepth(ur, map);
    float du = tapDepth(uu, map);
    float db = tapDepth(ub, map);
    area = inLineArea(p);
    if (max(max(dl, dr), max(du, db)) >= 1.0) {
        return 1.0; // outline against the void / 与虚空交界的轮廓
    }
    vec3 pl = viewPos(ul, dl);
    vec3 pr = viewPos(ur, dr);
    vec3 pu = viewPos(uu, du);
    vec3 pb = viewPos(ub, db);
    area = max(area, max(max(inLineArea(pl), inLineArea(pr)), max(inLineArea(pu), inLineArea(pb))));
    float b = max(bend(pl, p, pr), bend(pb, p, pu));
    // Thresholds rise with distance so far reveals keep only strong edges (depth precision falls off).
    // 阈值随距离升高，远处只保留明显的边（深度精度下降）。
    float low = 0.04 + range * 0.0015;
    return smoothstep(low, low + 0.08 + range * 0.001, b);
}

float pulseReveal(vec3 p, out float wave) {
    float reveal = 0.0;
    wave = 0.0;
    int count = int(PulseCount + 0.5);
    for (int i = 0; i < MAX_PULSES; i++) {
        if (i >= count) {
            break;
        }
        int o = i * PULSE_STRIDE;
        vec3 center = vec3(PulseData[o], PulseData[o + 1], PulseData[o + 2]);
        float radius = PulseData[o + 3];
        float age = PulseData[o + 4];
        float duration = max(PulseData[o + 5], 0.001);
        float expand = max(PulseData[o + 6], 0.001);
        float grow = clamp(age / expand, 0.0, 1.0);
        float front = radius * (1.0 - (1.0 - grow) * (1.0 - grow));
        float dist = length(p - center);
        float inside = 1.0 - smoothstep(front - 0.6, front, dist);
        float fade = 1.0 - smoothstep(max(expand, duration * 0.4), duration, age);
        float rim = mix(1.0, 0.6, smoothstep(radius * 0.6, radius, dist));
        reveal = max(reveal, inside * fade * rim);
        float sweep = 1.0 - smoothstep(expand, expand + 0.3, age);
        wave = max(wave, exp(-abs(dist - front) * WAVE_SHARPNESS) * sweep * fade);
    }
    return reveal;
}

float playerReveal(vec3 p) {
    float reveal = 0.0;
    int count = int(PlayerCount + 0.5);
    for (int i = 0; i < MAX_PLAYERS; i++) {
        if (i >= count) {
            break;
        }
        int o = i * PLAYER_STRIDE;
        vec3 center = vec3(PlayerData[o], PlayerData[o + 1], PlayerData[o + 2]);
        float near = 1.0 - smoothstep(PLAYER_REVEAL_RADIUS - 0.3, PLAYER_REVEAL_RADIUS, length(p - center));
        reveal = max(reveal, near * PlayerData[o + 3]);
    }
    return reveal;
}

// Identity-free ripple: expanding spherical shells at each perceived body whose centre is hidden; Java decides
// "hidden" once per body (line of sight), so no pixel re-projects or samples depth per body.
// 无身份信息的涟漪：在每个中心被遮挡的被感知身体处扩张的球壳；“被遮挡”由 Java 对每个身体判定一次（视线），
// 因此像素无需逐身体重新投影或采样深度。
float ripples(vec2 uv) {
    int count = int(PlayerCount + 0.5);
    bool anyHidden = false;
    for (int i = 0; i < MAX_PLAYERS; i++) {
        if (i >= count) {
            break;
        }
        anyHidden = anyHidden || PlayerHidden[i] > 0.0;
    }
    if (!anyHidden) {
        return 0.0;
    }
    vec3 dir = normalize(viewPos(uv, 1.0));
    vec3 dirUp = normalize(viewPos(uv + vec2(0.0, 1.0 / InSize.y), 1.0));
    float pixelAngle = max(length(dirUp - dir), 1.0e-5);
    float ripple = 0.0;
    for (int i = 0; i < MAX_PLAYERS; i++) {
        if (i >= count) {
            break;
        }
        float hidden = PlayerHidden[i];
        if (hidden <= 0.0) {
            continue;
        }
        int o = i * PLAYER_STRIDE;
        vec3 center = vec3(PlayerData[o], PlayerData[o + 1], PlayerData[o + 2]);
        float centerDistance = length(center);
        if (centerDistance < 0.75) {
            continue;
        }
        float cosAngle = dot(dir, center / centerDistance);
        if (cosAngle <= 0.0) {
            continue;
        }
        float angle = acos(clamp(cosAngle, -1.0, 1.0));
        float width = 1.3 * pixelAngle;
        for (int k = 0; k < 2; k++) {
            float t = fract(EchoTime / RIPPLE_PERIOD + float(k) * 0.5 + float(i) * 0.37);
            float shell = mix(0.3, 1.6, t);
            float shellAngle = asin(min(shell / centerDistance, 1.0));
            float ring = exp(-abs(angle - shellAngle) / width) * (1.0 - t) * smoothstep(0.0, 0.1, t);
            ripple = max(ripple, ring * hidden * PlayerData[o + 3]);
        }
    }
    return ripple * RIPPLE_BRIGHTNESS;
}

// Hidden bodies: a crisp outline with a faint fill up close, a soft blob far away, fainter with distance (D1).
// 被遮挡的身体：近处为清晰轮廓加淡淡的填充，远处为柔和的一团，随距离变淡（D1）。
float silhouettes(vec2 uv) {
    if (PlayerCount < 0.5) {
        return 0.0;
    }
    vec4 mask = texture(DiffuseSampler, uv);
    // A skipped blur leaves last frame's halo in the target: ignore it. / 跳过模糊时目标里是上一帧的光晕：忽略。
    vec4 blurred = BlurRange > 0.0 ? texture(SilBlurSampler, uv) : vec4(0.0);
    if (mask.r <= 0.0 && blurred.r <= 0.0) {
        return 0.0;
    }
    vec2 texel = 1.0 / InSize;
    float l = texture(DiffuseSampler, uv - vec2(texel.x, 0.0)).r;
    float r = texture(DiffuseSampler, uv + vec2(texel.x, 0.0)).r;
    float u = texture(DiffuseSampler, uv + vec2(0.0, texel.y)).r;
    float b = texture(DiffuseSampler, uv - vec2(0.0, texel.y)).r;
    float outline = max(max(abs(mask.r - l), abs(mask.r - r)), max(abs(mask.r - u), abs(mask.r - b)));
    // Each body pixel keeps its own distance; the blurred halo uses its contributors' distance.
    // 每个身体像素使用自己的距离；模糊光晕使用其来源的距离。
    float range = (mask.r > 0.0 ? mask.g : blurred.g) * 64.0;
    float crisp = max(outline, 0.22 * mask.r);
    float soft = blurred.r * 0.6;
    float body = mix(crisp, soft, smoothstep(3.5, 10.0, range));
    return body * mix(1.0, 0.25, smoothstep(4.0, 40.0, range));
}

// Distance fade shared by both kinds of line. / 两种线条共用的距离淡出。
float farFade(float range) {
    return mix(1.0, 0.6, smoothstep(30.0, 150.0, range));
}

void main() {
    float depth = sceneDepth(texCoord);
    float reveal = 0.0;
    float wave = 0.0;
    vec3 p = vec3(0.0);
    float range = 0.0;
    if (depth < 1.0) {
        p = viewPos(texCoord, depth);
        range = length(p);
        reveal = max(pulseReveal(p, wave), playerReveal(p));
    }
    float line = 0.0;
    float mapDepth = texture(MapDepthSampler, texCoord).r;
    if (mapDepth < 1.0) {
        vec3 mp = viewPos(texCoord, mapDepth);
        float mapRange = length(mp);
        // Something not in the map stands in front (it can only be in the world depth if revealed, a perceived body or
        // translucent terrain): the map behind it fades out as it is revealed, so a lit corpse hides the floor under it.
        // 有不在地图中的东西挡在前方（只有被显出的实体、被感知身体或半透明地形才会在世界深度中）：随其被显出，后方的地图
        // 淡出，因此被照亮的尸体会挡住其下方的地面。
        float cover = depth < 1.0 && range < mapRange - COVER_SLACK ? smoothstep(0.0, 0.5, reveal) : 0.0;
        float mapArea;
        line = edges(texCoord, mp, mapRange, true, mapArea) * mix(MAP_BRIGHTNESS, 1.0, reveal) * (1.0 - cover)
                * farFade(mapRange) * mapArea;
    }
    if (depth < 1.0) {
        if (reveal > 0.003) {
            float echoArea;
            float echo = edges(texCoord, p, range, false, echoArea);
            line = max(line, echo * reveal * farFade(range) * echoArea);
        }
        line = max(line, wave * WAVE_BRIGHTNESS * inLineArea(p));
    }
    float value = max(line, max(silhouettes(texCoord), ripples(texCoord)));
    fragColor = vec4(vec3(clamp(value, 0.0, 1.0)), 1.0);
}
