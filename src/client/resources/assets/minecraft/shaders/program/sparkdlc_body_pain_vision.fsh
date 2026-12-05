#version 150

// Pain view, pass 3: the composite. The sharp main picture is sharpened by a 3x3 unsharp mask on luminance only (the
// detail is the pixel's luma minus the luma of its 1-2-1 Gaussian blur, taken SHARPEN_STEP_AT_1080 texels apart on a
// 1080-row picture and scaled with the height, between texels through the pass's linear filtering; the detail is
// capped at DETAIL_LIMIT so the halo of a high-contrast edge does not blow out, and Sharpen times it is added to all
// three channels, which crisps edges without shifting hue or saturation). Toward the screen edges it then fades into
// the blurred picture of passes 1-2: the clear centre is an ellipse fitted to the screen (CLEAR_RADIUS of the
// half-axes), the blur reaches FULL_BLUR_RADIUS (past the middle of each edge, so the corners are fully blurred), and
// EdgeBlur scales how much of it shows.
// 疼痛视野第 3 步：合成。清晰主画面先经只作用于亮度的 3x3 反锐化掩模锐化（细节 = 像素亮度减去其 1-2-1 高斯模糊的亮度，
// 采样间距在 1080 行画面上为 SHARPEN_STEP_AT_1080 个纹素并随画面高度缩放，借该 pass 的线性过滤可落在纹素之间；细节限制在
// DETAIL_LIMIT 以内，使高对比边缘的光晕不会过曝；把 Sharpen 倍细节同等加到三个通道上，可在不改变色相与饱和度的前提下锐化
// 边缘）。然后向屏幕边缘渐变为第 1-2 步的模糊画面：清晰的中心是贴合屏幕的椭圆（半轴的 CLEAR_RADIUS 倍），模糊在
// FULL_BLUR_RADIUS 处达到完全（超过每条边的中点，因此四角完全模糊），EdgeBlur 决定模糊显示多少。

uniform sampler2D DiffuseSampler; // sharp main / 清晰主画面
uniform sampler2D BlurSampler;    // blurred main / 模糊后的主画面
uniform vec2 InSize;
uniform float Sharpen;
uniform float EdgeBlur;

in vec2 texCoord;

out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
// Unsharp-mask tap distance on a 1080-row picture, and the cap of the luma detail.
// 1080 行画面上反锐化掩模的采样间距，以及亮度细节的上限。
const float SHARPEN_STEP_AT_1080 = 2.0;
const float DETAIL_LIMIT = 0.3;
// Ellipse radii, in half-axes of the screen (1.0 = the middle of an edge, 1.414 = a corner).
// 椭圆半径，以屏幕半轴计（1.0 = 边的中点，1.414 = 角）。
const float CLEAR_RADIUS = 0.5;
const float FULL_BLUR_RADIUS = 1.2;

float luma(vec2 offset) {
    return dot(texture(DiffuseSampler, texCoord + offset).rgb, LUMA);
}

void main() {
    vec4 center = texture(DiffuseSampler, texCoord);
    vec2 texel = max(1.0, SHARPEN_STEP_AT_1080 * InSize.y / 1080.0) / InSize;
    float blurredLuma = (4.0 * dot(center.rgb, LUMA)
            + 2.0 * (luma(vec2(texel.x, 0.0)) + luma(vec2(-texel.x, 0.0))
                   + luma(vec2(0.0, texel.y)) + luma(vec2(0.0, -texel.y)))
            + luma(texel) + luma(-texel) + luma(vec2(texel.x, -texel.y)) + luma(vec2(-texel.x, texel.y))) / 16.0;
    float detail = clamp(dot(center.rgb, LUMA) - blurredLuma, -DETAIL_LIMIT, DETAIL_LIMIT);
    vec3 sharpened = clamp(center.rgb + Sharpen * detail, 0.0, 1.0);

    float distanceFromCentre = length((texCoord - 0.5) * 2.0);
    float edge = EdgeBlur * smoothstep(CLEAR_RADIUS, FULL_BLUR_RADIUS, distanceFromCentre);
    vec3 blurred = texture(BlurSampler, texCoord).rgb;
    fragColor = vec4(mix(sharpened, blurred, edge), 1.0);
}
