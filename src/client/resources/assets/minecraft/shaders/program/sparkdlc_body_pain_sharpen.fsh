#version 150

// Pain screen sharpening (body conditions): a 3x3 unsharp mask on luminance only. The detail is the pixel's luma
// minus the luma of its 1-2-1 Gaussian blur; adding Amount times that detail to all three channels sharpens edges
// without shifting hue or saturation. The kernel step grows with the picture height (1 texel up to 1080 rows,
// 2 at 2160), so the effect reads alike on high-resolution screens.
// 疼痛画面锐化（伤病状态）：只作用于亮度的 3x3 反锐化掩模。细节 = 像素亮度减去其 1-2-1 高斯模糊的亮度；把 Amount 倍细节
// 同等加到三个通道上，可在不改变色相与饱和度的前提下锐化边缘。核步长随画面高度增大（1080 行以内为 1 个纹素，2160 行为 2 个），
// 因此在高分辨率屏幕上观感相近。

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform float Amount;

in vec2 texCoord;

out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

float luma(vec2 offset) {
    return dot(texture(DiffuseSampler, texCoord + offset).rgb, LUMA);
}

void main() {
    vec4 center = texture(DiffuseSampler, texCoord);
    float steps = max(1.0, floor(InSize.y / 1080.0 + 0.5));
    vec2 texel = steps / InSize;
    float blurred = (4.0 * dot(center.rgb, LUMA)
            + 2.0 * (luma(vec2(texel.x, 0.0)) + luma(vec2(-texel.x, 0.0))
                   + luma(vec2(0.0, texel.y)) + luma(vec2(0.0, -texel.y)))
            + luma(texel) + luma(-texel) + luma(vec2(texel.x, -texel.y)) + luma(vec2(-texel.x, texel.y))) / 16.0;
    float detail = dot(center.rgb, LUMA) - blurred;
    fragColor = vec4(clamp(center.rgb + Amount * detail, 0.0, 1.0), 1.0);
}
