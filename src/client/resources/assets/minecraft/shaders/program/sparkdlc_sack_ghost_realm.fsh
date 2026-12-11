#version 150

// Derived from StarRailExpress assets/minecraft/shaders/program/otherworld.fsh at commit
// 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see
// THIRD_PARTY_NOTICES.md.
// The Sack Ghost realm's screen (client.role.killer.sackghost.realm.SackGhostRealmShader): an edge-only warp of at
// most 0.9 px, 12 % desaturation with a slight red tint, edge darkening, slow dark-red cracks along the screen border
// and light grain. Strength fades the whole effect (0 = untouched), RealmTime drives the motion, Pressure is the elapsed
// share of the realm, Condemned the local player's death mark, Entry the first 32 ticks. Besides the comments, one
// thing differs from the upstream shader: its time uniform "Time" is named "RealmTime" here. Vanilla's post pass
// overwrites any uniform called "Time" with its own value every frame (upstream's pass got the partial tick, so its
// breathing, crack drift and grain never advanced); RealmTime carries the seconds since the realm reached this client,
// which is what the formulas below were written for. (The Specter's own filter is the unrelated program
// sparkdlc_otherworld.)
// 布袋鬼里世界的画面（client.role.killer.sackghost.realm.SackGhostRealmShader）：仅在边缘、最多 0.9 像素的扭曲，12% 去饱和并略微偏红，
// 边缘压暗，沿屏幕边框缓慢漂移的暗红裂纹与轻微颗粒。Strength 控制整体强度（0 为原样），RealmTime 驱动动画，Pressure 为里世界已过比例，
// Condemned 为本地玩家的死亡标记，Entry 为最初 32 刻。除注释外，与上游着色器只有一处不同：时间 uniform “Time” 在这里名为 “RealmTime”。
// 原版后处理 pass 每帧都会用自己的值覆盖名为 “Time” 的 uniform（上游的 pass 收到的是 partial tick，因此其呼吸、裂纹漂移与颗粒从未推进）；
// RealmTime 传入的是里世界到达本客户端以来的秒数，这正是下方公式所依据的量。（幽灵自己的滤镜是无关的程序 sparkdlc_otherworld。）

uniform sampler2D DiffuseSampler;
uniform float Strength;
uniform float RealmTime;
uniform float Pressure;
uniform float Condemned;
uniform float Entry;
uniform vec2 OutSize;

in vec2 texCoord;
out vec4 fragColor;

float grainHash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    float strength = clamp(Strength, 0.0, 1.0);
    float pressure = clamp(Pressure, 0.0, 1.0);
    float condemned = clamp(Condemned, 0.0, 1.0);
    float entry = clamp(Entry, 0.0, 1.0);
    vec2 pixel = 1.0 / max(OutSize, vec2(1.0));
    vec2 centered = (texCoord - 0.5) * vec2(1.0, 1.1);
    float edge = smoothstep(0.30, 0.72, length(centered));
    float breath = 0.5 + 0.5 * sin(RealmTime * (1.6 + pressure * 0.8));

    // 扭曲只在外围，位移每轴最多 0.9 像素；不移动准星附近的场景。
    vec2 warp = vec2(sin(texCoord.y * 32.0 + RealmTime * 0.4),
                     sin(texCoord.x * 27.0 - RealmTime * 0.32));
    vec2 uv = clamp(texCoord + warp * pixel * 0.9 * edge * strength * (0.2 + pressure * 0.8),
                    pixel * 0.5, vec2(1.0) - pixel * 0.5);
    vec3 color = texture(DiffuseSampler, uv).rgb;

    // 中央仅轻微去饱和/压暗，保留路线、玩家和手持物的辨识度。
    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(color, vec3(luma), strength * 0.12);
    color *= mix(vec3(1.0), vec3(1.0, 0.975, 0.97), strength);
    float darkness = 0.05 + edge * (0.13 + pressure * 0.08 + breath * 0.035
                                   + condemned * 0.04 + entry * 0.035);
    color *= 1.0 - strength * darkness;

    // 缓慢漂移的暗红裂纹限于屏幕外沿，不使用白闪或快速明暗跳变。
    float sideSeam = 0.045 + sin(texCoord.y * 21.0 + RealmTime * 0.12) * 0.012
                           + sin(texCoord.y * 97.0) * 0.004;
    float topSeam = 0.038 + sin(texCoord.x * 24.0 - RealmTime * 0.10) * 0.009
                          + sin(texCoord.x * 113.0) * 0.003;
    float sideWidth = max(pixel.x, 0.0007);
    float topWidth = max(pixel.y, 0.0007);
    float sideCrack = 1.0 - smoothstep(sideWidth, sideWidth * 3.0,
            abs(min(texCoord.x, 1.0 - texCoord.x) - sideSeam));
    float topCrack = 1.0 - smoothstep(topWidth, topWidth * 3.0,
            abs(min(texCoord.y, 1.0 - texCoord.y) - topSeam));
    float cracks = max(sideCrack, topCrack * 0.75);
    color += vec3(0.28, 0.014, 0.024) * cracks * strength
             * (0.22 + pressure * 0.15 + entry * 0.40 + condemned * 0.35);
    color = mix(color, vec3(max(color.r, 0.16), color.g * 0.72, color.b * 0.76),
                edge * strength * condemned * 0.13);

    // 低幅度颗粒随倒计时增强；中心噪声极弱，不叠加模糊或色差。
    float grain = grainHash(floor(texCoord * OutSize * 0.5) + floor(RealmTime * 8.0)) - 0.5;
    color += grain * strength * (0.002 + pressure * 0.006) * (0.2 + edge * 0.8);
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
