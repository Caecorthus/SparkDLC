#version 150

// Derived from StarRailExpress assets/minecraft/shaders/program/made_in_heaven.fsh at commit
// 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see
// THIRD_PARTY_NOTICES.md.
// The Priest's heaven screen (client.role.civilian.priest.PriestHeavenShader): a warm golden tint, glow and vignette
// that grow with Strength, and a swirl, squeeze and colour fringe that grow with Strength^2.35, so the transformation
// and the chant only tint the picture and the acceleration bends it. Time turns the swirl. Only the comments differ
// from the upstream shader.
// 神父的天堂画面（client.role.civilian.priest.PriestHeavenShader）：暖金色染色、辉光与暗角随 Strength 增强，旋绕、挤压与色差随
// Strength^2.35 增强，因此转变与咏诵阶段只给画面染色，加速阶段才扭曲画面。Time 驱动旋绕。与上游着色器只有注释不同。

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Strength;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 uv = texCoord;
    vec2 center = vec2(0.5, 0.5);
    vec2 toCenter = uv - center;
    float dist = length(toCenter);
    vec2 dir = normalize(toCenter + vec2(0.0001));

    float s = clamp(Strength, 0.0, 1.0);
    // Low strength is almost only the tint; the swirl and squeeze climb steeply, so nobody gets dizzy before the
    // acceleration. / 低强度几乎只有暖金染色；旋绕与挤压随强度陡增，避免转变与咏诵阶段眩晕。
    float tintAmt = s * 0.38;
    float warp = pow(s, 2.35) * 0.48;

    float crush = mix(1.0, 0.78, warp);
    float ang = warp * (0.08 + Time * 0.16) + dist * warp * 0.28;
    float ca = cos(ang);
    float sa = sin(ang);
    vec2 crushed = toCenter * crush;
    vec2 spun = vec2(
        crushed.x * ca - crushed.y * sa,
        crushed.x * sa + crushed.y * ca
    );
    vec2 warped = center + spun + dir * (warp * 0.12 * dist * dist);

    float ab = 0.012 * warp;
    float r = texture(DiffuseSampler, warped + dir * ab).r;
    float g = texture(DiffuseSampler, warped).g;
    float b = texture(DiffuseSampler, warped - dir * ab).b;
    vec3 col = vec3(r, g, b);

    vec3 gold = vec3(1.0, 0.91, 0.66);
    vec3 warm = vec3(1.0, 0.96, 0.88);
    vec3 tint = mix(warm, gold, clamp(dist * 0.75, 0.0, 1.0));
    col = mix(col, col * tint, tintAmt);

    float glow = pow(max(0.0, 1.0 - dist), 3.0) * tintAmt * 0.16;
    col += gold * glow;

    float vignette = smoothstep(1.4, 0.28, dist);
    col *= mix(1.0, vignette, tintAmt * 0.28);

    vec4 base = texture(DiffuseSampler, uv);
    float mixAmt = clamp(tintAmt * 1.05 + warp * 0.35, 0.0, 0.85);
    vec3 finalColor = mix(base.rgb, col, mixAmt);
    fragColor = vec4(finalColor, base.a);
}
