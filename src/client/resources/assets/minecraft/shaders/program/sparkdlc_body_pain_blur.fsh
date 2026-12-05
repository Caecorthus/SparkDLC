#version 150

// Pain view, passes 1-2: one direction of a separable Gaussian of the world picture, at full resolution; the
// composite (sparkdlc_body_pain_vision) shows it toward the screen edges. The radius scales with the picture height,
// so the blur covers the same share of the screen at any resolution. Every texel within the radius is read: beside the
// centre tap, each tap sits between two texels and linear filtering (the pass's use_linear_filter) averages the pair,
// so thin lines do not turn into stripes and the tap count is half the texel count.
// 疼痛视野第 1-2 步：世界画面可分离高斯模糊的一个方向，全分辨率；合成步（sparkdlc_body_pain_vision）把它显示在屏幕边缘。
// 半径随画面高度缩放，因此任意分辨率下模糊覆盖屏幕的比例相同。半径内每个纹素都会被读取：除中心采样外，每个采样点位于两个
// 纹素之间，由线性过滤（该 pass 的 use_linear_filter）对这一对取平均，因此细线不会变成条纹，采样数也只有纹素数的一半。

uniform sampler2D DiffuseSampler;

uniform vec2 OutSize;
uniform vec2 BlurDir;

in vec2 texCoord;

out vec4 fragColor;

// The radius in texels on a 1080-row picture, and the most pair taps per side (enough for a 4K picture).
// 1080 行画面上以纹素计的半径，以及每侧最多的成对采样数（足够 4K 画面）。
const float RADIUS_AT_1080 = 20.0;
const int MAX_PAIR_TAPS = 24;

void main() {
    vec2 size = max(OutSize, vec2(1.0));
    float radius = max(RADIUS_AT_1080 * size.y / 1080.0, 1.5);
    int pairTaps = int(ceil((radius - 0.5) / 2.0));
    float sigma = radius / 2.5;
    vec2 texel = BlurDir / size;
    vec3 sum = texture(DiffuseSampler, texCoord).rgb;
    float total = 1.0;
    for (int i = 0; i < MAX_PAIR_TAPS; i++) {
        if (i >= pairTaps) {
            break;
        }
        // Between texels 2i+1 and 2i+2; the weight stands for both. / 位于纹素 2i+1 与 2i+2 之间；权重代表这两个纹素。
        float offset = 1.5 + 2.0 * float(i);
        float weight = 2.0 * exp(-0.5 * offset * offset / (sigma * sigma));
        sum += (texture(DiffuseSampler, texCoord + texel * offset).rgb
                + texture(DiffuseSampler, texCoord - texel * offset).rgb) * weight;
        total += 2.0 * weight;
    }
    fragColor = vec4(sum / total, 1.0);
}
