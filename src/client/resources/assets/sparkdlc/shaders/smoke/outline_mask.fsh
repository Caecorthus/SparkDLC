#version 150

// Per-pixel smoke mask for the post-processed entity-outline target (SmokeOutlineMask). Each outline pixel takes the
// eye distance of its silhouette: the depth captured before the sobel/blur chain at the pixel itself or, for edge pixels
// the chain spread outside the body, the nearest Chebyshev ring within SEARCH_RADIUS that holds any silhouette, taking
// that ring's FARTHEST depth (fail closed). No silhouette nearby counts as infinitely far, so an outline drawn without
// depth takes the ray's whole optical depth. The optical depth at that distance is decoded from the checkpoint texel
// (SmokeOcclusion layout) and alpha falls linearly from 1 at the fade start to 0 at the hidden depth, interpolated
// bilinearly in visibility space across the occlusion texels.
// With IN_PLACE (bounded outline regions, SmokeOutlineMask) the outline colour is not read: the pass writes only the
// visibility as alpha and blending (dst.rgb kept, dst.a * src.a) scales the target in place, so no copy is needed.
// A silhouette depth of exactly 0 is a teammate's (SmokeOutlineMask draws it with glDepthRange(0, 0), SmokeCohortSight).
// It counts only when no other body's silhouette lies within SEARCH_RADIUS, because the sobel/blur chain mixes outlines
// that far: then the pixel is left untouched. Otherwise the nearest ring holding another body gives that body's
// farthest depth and the pixel is masked as usual, so a teammate never carries another body's outline through smoke
// (its own outline may lose those few pixels: fail closed).
// 后处理后实体描边目标的逐像素烟雾遮罩（SmokeOutlineMask）。每个描边像素取其剪影的视距：像素本身在 sobel/模糊之前捕获的
// 深度；对于被后处理扩散到身体外侧的边缘像素，取 SEARCH_RADIUS 内最近一圈有剪影的切比雪夫环，并取该环中最远的深度
// （失败即遮挡）。附近没有剪影视为无限远，因此没有深度的描边承受整条视线的光学厚度。该视距处的光学厚度从检查点纹素解出
// （SmokeOcclusion 布局），alpha 从开始变淡处的 1 线性降到消失厚度处的 0，在遮挡纹素之间按可见度做双线性插值。
// 定义 IN_PLACE 时（描边区域有界，SmokeOutlineMask）不读取描边颜色：只把可见度写为 alpha，由混合（保留 dst.rgb，
// dst.a * src.a）原地缩放目标，因此无需拷贝。
// 剪影深度恰为 0 的是队友（SmokeOutlineMask 以 glDepthRange(0, 0) 绘制，SmokeCohortSight）。只有 SEARCH_RADIUS 内没有其他
// 身体的剪影时它才算数（sobel/模糊会把这个范围内的描边混在一起），此时该像素保持不变；否则取最近一圈含其他身体的环中
// 那些身体的最远深度，照常遮罩，因此队友绝不会把其他身体的描边带出烟（队友自己的描边可能因此少几个像素：失败即遮挡）。

#define SEARCH_RADIUS 3
#define CHECKPOINTS 4

uniform sampler2D OutlineColor;
uniform sampler2D SilhouetteDepth;
uniform sampler2D Occlusion;
uniform mat4 InverseViewProjection;
uniform vec2 PassSize;
uniform vec2 OcclusionSize;
uniform float Checkpoints[CHECKPOINTS];
uniform float Never;

out vec4 fragColor;

// Depth 0 (a teammate) only when no other body is within SEARCH_RADIUS; 1 when no silhouette is.
// 仅当 SEARCH_RADIUS 内没有其他身体时返回 0（队友）；完全没有剪影时返回 1。
float silhouetteDepth(ivec2 pixel) {
    float centre = texelFetch(SilhouetteDepth, pixel, 0).r;
    if (centre > 0.0 && centre < 1.0) {
        return centre;
    }
    bool teammate = centre <= 0.0;
    ivec2 top = ivec2(PassSize) - 1;
    for (int r = 1; r <= SEARCH_RADIUS; r++) {
        float farthest = -1.0;
        for (int i = -r; i < r; i++) {
            float a = texelFetch(SilhouetteDepth, clamp(pixel + ivec2(i, -r), ivec2(0), top), 0).r;
            float b = texelFetch(SilhouetteDepth, clamp(pixel + ivec2(r, i), ivec2(0), top), 0).r;
            float c = texelFetch(SilhouetteDepth, clamp(pixel + ivec2(-i, r), ivec2(0), top), 0).r;
            float d = texelFetch(SilhouetteDepth, clamp(pixel + ivec2(-r, -i), ivec2(0), top), 0).r;
            if (a < 1.0) { if (a > 0.0) farthest = max(farthest, a); else teammate = true; }
            if (b < 1.0) { if (b > 0.0) farthest = max(farthest, b); else teammate = true; }
            if (c < 1.0) { if (c > 0.0) farthest = max(farthest, c); else teammate = true; }
            if (d < 1.0) { if (d > 0.0) farthest = max(farthest, d); else teammate = true; }
        }
        if (farthest > 0.0) {
            return farthest;
        }
    }
    return teammate ? 0.0 : 1.0;
}

// Mirrors SmokeShaderReference.opticalDepthAt (tests). / 对应 SmokeShaderReference.opticalDepthAt（测试）。
float opticalDepthAt(vec4 texel, float distance) {
    float value[CHECKPOINTS] = float[CHECKPOINTS](texel.x, texel.y, texel.z, texel.w);
    if (value[0] < 0.0 || value[0] >= Never || distance < value[0]) {
        return 0.0;
    }
    float previousDistance = value[0];
    float previousDepth = Checkpoints[0];
    for (int i = 1; i < CHECKPOINTS; i++) {
        if (value[i] < 0.0) {
            return -value[i];
        }
        if (value[i] >= Never) {
            return Checkpoints[i];
        }
        if (distance < value[i]) {
            float span = max(value[i] - previousDistance, 1.0e-4);
            return mix(previousDepth, Checkpoints[i], (distance - previousDistance) / span);
        }
        previousDistance = value[i];
        previousDepth = Checkpoints[i];
    }
    return Checkpoints[CHECKPOINTS - 1];
}

float visibility(vec4 texel, float distance) {
    float fade = Checkpoints[0];
    return 1.0 - clamp((opticalDepthAt(texel, distance) - fade) / (Checkpoints[CHECKPOINTS - 1] - fade), 0.0, 1.0);
}

vec4 occlusionTexel(ivec2 texel) {
    ivec2 top = ivec2(OcclusionSize) - 1;
    return texelFetch(Occlusion, clamp(texel, ivec2(0), top), 0);
}

// No smoke on this texel's ray: opticalDepthAt answers 0 at every distance (its first test), so with Checkpoints[0]
// > 0 the visibility is exactly 1. Mirrors SmokeShaderReference.smokeless (tests).
// 该纹素的视线上没有烟：opticalDepthAt 在任何距离都返回 0（其第一个判断），Checkpoints[0] > 0 时可见度恰为 1。
// 对应 SmokeShaderReference.smokeless（测试）。
bool smokeless(vec4 texel) {
    return texel.x < 0.0 || texel.x >= Never;
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
#ifndef IN_PLACE
    vec4 color = texelFetch(OutlineColor, pixel, 0);
    if (color.a <= 0.0) {
        discard;
    }
#endif
    vec2 uv = gl_FragCoord.xy / PassSize;
    vec2 cell = uv * OcclusionSize - 0.5;
    vec2 base = floor(cell);
    vec2 f = cell - base;
    ivec2 b = ivec2(base);
    // The four texels v blends, read before the silhouette search (up to 49 depth reads): with no smoke on any of
    // their rays, each visibility is exactly 1, so v is 1 and the pixel would be discarded below anyway.
    // v 所混合的 4 个纹素，在剪影搜索（最多 49 次深度读取）之前读取：它们的视线上都没有烟时，每个可见度都恰为 1，
    // v 为 1，该像素在下面本就会被丢弃。
    vec4 texel00 = occlusionTexel(b);
    vec4 texel10 = occlusionTexel(b + ivec2(1, 0));
    vec4 texel01 = occlusionTexel(b + ivec2(0, 1));
    vec4 texel11 = occlusionTexel(b + ivec2(1, 1));
    if (smokeless(texel00) && smokeless(texel10) && smokeless(texel01) && smokeless(texel11)) {
        discard;
    }
    float depth = silhouetteDepth(pixel);
    if (depth <= 0.0) {
        discard;
    }
    float distance = 1.0e30;
    if (depth < 1.0) {
        vec4 point = InverseViewProjection * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
        distance = length(point.xyz / point.w);
    }
    float v = mix(mix(visibility(texel00, distance), visibility(texel10, distance), f.x),
                  mix(visibility(texel01, distance), visibility(texel11, distance), f.x), f.y);
    if (v >= 1.0) {
        discard;
    }
#ifdef IN_PLACE
    fragColor = vec4(0.0, 0.0, 0.0, v);
#else
    fragColor = vec4(color.rgb, color.a * v);
#endif
}
