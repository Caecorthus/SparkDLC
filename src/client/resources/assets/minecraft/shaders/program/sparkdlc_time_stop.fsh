#version 150

// Derived from StarRailExpress assets/minecraft/shaders/program/timestop.fsh at commit
// 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see
// THIRD_PARTY_NOTICES.md.
// The time stop's grey world (client.timestop.TimeStopScreenFilter): a ripple out from the centre while TimeProgress
// is up (the opening 1.95 s), then a jitter, a slight colour fringe, grey with grain and a vignette, mixed over the
// picture by StopAmount (0 = untouched, 1 = full grey). TimeTotal drives the grain. Only the comments differ from
// the upstream shader.
// 时停的灰色世界（client.timestop.TimeStopScreenFilter）：TimeProgress 不为零时（开场 1.95 秒）从中心扩散波纹，然后是抖动、轻微
// 色差、带颗粒的灰度与暗角，按 StopAmount 混合到画面上（0 为原样，1 为全灰）。TimeTotal 驱动颗粒。与上游着色器只有注释不同。

uniform sampler2D DiffuseSampler;

uniform float TimeProgress;
uniform float StopAmount;
uniform float TimeTotal;
uniform vec2 OutSize;

in vec2 texCoord;
out vec4 fragColor;

float rand(vec2 co) {
    return fract(sin(dot(co.xy, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec2 uv = texCoord;
    vec2 center = vec2(0.5, 0.5);
    float dist = distance(uv, center);

    // Time ripple (distortion). / 时间波纹（扭曲）。
    float ripple = sin(dist * 30.0 - TimeProgress * 15.0) * 0.015 * StopAmount;
    uv += normalize(uv - center) * ripple;

    // Slight jitter. / 微抖动。
    float jitter = (rand(uv + TimeTotal) - 0.5) * 0.005 * StopAmount;
    uv += jitter;

    // Colour fringe. / 色差。
    float aberr = 0.002 * StopAmount;
    vec3 col;
    col.r = texture(DiffuseSampler, uv + vec2(aberr, 0.0)).r;
    col.g = texture(DiffuseSampler, uv).g;
    col.b = texture(DiffuseSampler, uv - vec2(aberr, 0.0)).b;

    // To grey. / 转为灰度。
    float gray = dot(col, vec3(0.299, 0.587, 0.114));

    // Grain. / 颗粒噪声。
    float grain = (rand(vec2(uv.x + TimeProgress, uv.y - TimeProgress)) - 0.5) * 0.12 * StopAmount;
    gray += grain;

    // Vignette. / 暗角。
    float vignette = smoothstep(0.9, 0.3, dist);
    gray *= vignette;

    // Mix colour and grey by StopAmount. / 按 StopAmount 混合彩色原图与黑白特效。
    vec3 finalColor = mix(col, vec3(gray), StopAmount);

    fragColor = vec4(finalColor, 1.0);
}
