#version 150

// The Noose victim's view (client.item.noose.NooseStrangleView): a 3x3 unsharp mask on luminance, then desaturation.
// Amount scales the added detail (0 = off, about 2.5 at the end of the strangle); Saturation is 1 for full colour and
// 0 for grey. The detail is taken from luminance only, so sharpening never shifts hues; the sum is clamped before the
// grey mix so a strong Amount cannot ring into negative colours.
// 套绳受害者的画面（client.item.noose.NooseStrangleView）：先在亮度上做 3x3 反锐化掩模，再去饱和。Amount 控制叠加的细节
// （0 为关闭，勒杀结束时约 2.5）；Saturation 为 1 时全彩、为 0 时全灰。细节只取自亮度，因此锐化不会改变色相；在灰度混合前
// 先钳制结果，较大的 Amount 也不会振铃成负颜色。

uniform sampler2D DiffuseSampler;
uniform float Amount;
uniform float Saturation;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

float luma(vec2 offset) {
    return dot(texture(DiffuseSampler, texCoord + offset * oneTexel).rgb, LUMA);
}

void main() {
    vec4 center = texture(DiffuseSampler, texCoord);
    float centerLuma = dot(center.rgb, LUMA);
    // 1-2-1 Gaussian over the 3x3 neighbourhood (weights sum to 16). / 3x3 邻域的 1-2-1 高斯（权重和为 16）。
    float blurred = (luma(vec2(-1.0, -1.0)) + luma(vec2(1.0, -1.0)) + luma(vec2(-1.0, 1.0)) + luma(vec2(1.0, 1.0))
            + 2.0 * (luma(vec2(0.0, -1.0)) + luma(vec2(-1.0, 0.0)) + luma(vec2(1.0, 0.0)) + luma(vec2(0.0, 1.0)))
            + 4.0 * centerLuma) / 16.0;
    vec3 sharpened = clamp(center.rgb + vec3((centerLuma - blurred) * Amount), 0.0, 1.0);
    vec3 grey = vec3(dot(sharpened, LUMA));
    fragColor = vec4(mix(grey, sharpened, Saturation), 1.0);
}
