/*
 * Behavioral port of StarRailExpress's skybox types — licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent.scene;

import java.util.Locale;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The map skybox types of the original, ported bit for bit: every style is procedural, the same
 * station-sky algorithm of the hub world re-parameterized (colors, galaxy band direction and
 * strength, star density, meteor strength), so no texture ever scales up into pixels. The wire
 * type name parses case-insensitively against these canonical names; an unknown or empty name
 * means no skybox, exactly what the original's NONE meant.
 * 原作地图天空盒类型逐位移植：每种样式都是程序化生成——主城 station_sky 算法的换参版本
 * （配色、银河带方向与强度、星点密度、流星强度），因此没有任何贴图会被放大成像素块。
 * 线上类型名按这些规范名大小写不敏感解析；未知或空名即无天空盒，与原作 NONE 同义。
 */
public enum SceneSkyboxType {
    /** 像素夜空：近黑的底 + 密集小白点，没有银河带也没有星云。 */
    PIXEL_NIGHT(new Style(
            new Vec3d(0.004, 0.005, 0.012), new Vec3d(0.010, 0.012, 0.026),
            Vec3d.ZERO, Vec3d.ZERO, Vec3d.ZERO,
            new Vec3d(0.25, 0.30, 0.45), new Vec3d(0.42, 0.58, -0.70),
            7.5f, 0.0f, 3.6f, 0.0f,
            95.0f, 0.94f, 1.0f, 0.05f,
            0.0f, 0.0f, 0.0f)),
    /** 银河：银白银河带 + 细密星点。 */
    GALAXY(new Style(
            new Vec3d(0.008, 0.010, 0.022), new Vec3d(0.016, 0.020, 0.040),
            new Vec3d(0.16, 0.20, 0.32), new Vec3d(0.26, 0.32, 0.46), new Vec3d(0.34, 0.28, 0.42),
            new Vec3d(0.40, 0.48, 0.70), new Vec3d(0.42, 0.58, -0.70),
            5.0f, 1.25f, 4.2f, 0.95f,
            78.0f, 0.90f, 1.35f, 0.10f,
            0.6f, 0.0f, 0.0f)),
    /** 红蓝星云。 */
    STAR_CLOUD(new Style(
            new Vec3d(0.022, 0.006, 0.014), new Vec3d(0.034, 0.012, 0.030),
            new Vec3d(0.62, 0.12, 0.16), new Vec3d(0.12, 0.28, 0.68), new Vec3d(0.38, 0.14, 0.34),
            new Vec3d(0.45, 0.35, 0.72), new Vec3d(0.42, 0.58, -0.70),
            6.0f, 1.45f, 3.2f, 1.70f,
            58.0f, 0.93f, 0.95f, 0.18f,
            0.9f, 0.0f, 0.0f)),
    /** 紫色星云。 */
    PURPLE_SKY(new Style(
            new Vec3d(0.016, 0.008, 0.028), new Vec3d(0.026, 0.014, 0.046),
            new Vec3d(0.36, 0.14, 0.62), new Vec3d(0.16, 0.26, 0.70), new Vec3d(0.44, 0.20, 0.52),
            new Vec3d(0.45, 0.30, 0.82), new Vec3d(0.42, 0.58, -0.70),
            6.5f, 1.35f, 3.0f, 1.70f,
            58.0f, 0.93f, 0.90f, 0.20f,
            0.9f, 0.0f, 0.0f)),
    /** 幽匿深蓝星云。 */
    SCULK_SKY(new Style(
            new Vec3d(0.006, 0.014, 0.022), new Vec3d(0.010, 0.026, 0.040),
            new Vec3d(0.10, 0.32, 0.44), new Vec3d(0.06, 0.18, 0.36), new Vec3d(0.16, 0.36, 0.42),
            new Vec3d(0.20, 0.58, 0.72), new Vec3d(0.42, 0.58, -0.70),
            7.0f, 1.15f, 3.4f, 1.45f,
            62.0f, 0.94f, 0.85f, 0.16f,
            0.6f, 0.0f, 0.0f)),
    /** 毒绿星云。 */
    POISON_CLOUD(new Style(
            new Vec3d(0.014, 0.022, 0.008), new Vec3d(0.020, 0.032, 0.012),
            new Vec3d(0.30, 0.56, 0.14), new Vec3d(0.48, 0.58, 0.18), new Vec3d(0.16, 0.36, 0.22),
            new Vec3d(0.42, 0.72, 0.26), new Vec3d(0.42, 0.58, -0.70),
            6.5f, 1.25f, 3.4f, 1.55f,
            60.0f, 0.93f, 0.90f, 0.16f,
            0.6f, 0.0f, 0.0f)),
    /** 纯白天空（当作「没有天空」的遮罩用）。 */
    WHITE(new Style(
            new Vec3d(0.82, 0.85, 0.90), new Vec3d(0.94, 0.96, 1.00),
            Vec3d.ZERO, Vec3d.ZERO, Vec3d.ZERO,
            new Vec3d(1.0, 1.0, 1.0), new Vec3d(0.42, 0.58, -0.70),
            7.5f, 0.0f, 3.6f, 0.0f,
            58.0f, 0.93f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f)),
    /** 太极图：解析式绘制（把经典太极按等距柱状投影卷到球面上），不用任何贴图。 */
    YINYANG(new Style(
            new Vec3d(0.02, 0.02, 0.03), new Vec3d(0.96, 0.96, 0.96),
            Vec3d.ZERO, Vec3d.ZERO, Vec3d.ZERO,
            new Vec3d(1.0, 1.0, 1.0), new Vec3d(0.42, 0.58, -0.70),
            7.5f, 0.0f, 3.6f, 0.0f,
            58.0f, 0.93f, 0.0f, 0.0f,
            0.0f, 1.7f, 4.0f)),
    /** 云隙光：黄昏时分的云层，低角度的暖光源照亮云海，云缝里露出星空。 */
    CLOUD_GLOW(new Style(
            new Vec3d(0.055, 0.060, 0.078), new Vec3d(0.016, 0.021, 0.038),
            new Vec3d(0.050, 0.060, 0.080), new Vec3d(0.78, 0.62, 0.34), new Vec3d(0.10, 0.12, 0.18),
            new Vec3d(0.60, 0.45, 0.22), new Vec3d(0.80, 0.10, -0.59),
            5.0f, 1.15f, 3.2f, 1.05f,
            58.0f, 0.93f, 0.85f, 0.0f,
            0.0f, 0.0f, 1.0f)),
    /** 东方快车夜雪：雪原、极光、弯月，地平线上是远处列车/车站的暖光。 */
    ORIENT_EXPRESS(new Style(
            new Vec3d(0.055, 0.070, 0.105), new Vec3d(0.010, 0.016, 0.035),
            new Vec3d(0.30, 0.95, 0.72), new Vec3d(0.42, 0.55, 1.00), new Vec3d(0.85, 0.55, 0.22),
            new Vec3d(0.95, 0.93, 0.85), new Vec3d(0.45, 0.42, -0.79),
            0.85f, 1.1f, 6.0f, 0.28f,
            62.0f, 0.92f, 1.15f, 0.75f,
            1.70f, 0.032f, 3.0f)),
    /** 黑洞：吸积盘 + 光子环 + 引力透镜，纯解析式计算（无贴图、无光线步进）。 */
    BLACK_HOLE(new Style(
            new Vec3d(0.010, 0.014, 0.028), new Vec3d(0.016, 0.024, 0.048),
            new Vec3d(1.00, 0.95, 0.88), new Vec3d(1.00, 0.52, 0.18), new Vec3d(0.45, 0.60, 0.95),
            new Vec3d(1.00, 0.93, 0.80), new Vec3d(0.52, 0.30, -0.80),
            0.13f, 1.52f, 0.19f, 0.32f,
            85.0f, 0.95f, 0.80f, 0.0f,
            1.70f, 1.40f, 2.0f)),
    /** 空间站星空：主城那套深空银河（银河带、星云、流星），参数与主城完全一致。 */
    STATION_STARFIELD(new Style(
            new Vec3d(0.010, 0.014, 0.032), new Vec3d(0.020, 0.036, 0.078),
            new Vec3d(0.11, 0.24, 0.44), new Vec3d(0.24, 0.48, 0.72), new Vec3d(0.22, 0.16, 0.46),
            new Vec3d(0.32, 0.68, 0.96), new Vec3d(0.42, 0.58, -0.70),
            7.5f, 1.0f, 3.6f, 1.0f,
            58.0f, 0.91f, 1.15f, 0.18f,
            1.0f, 0.0f, 0.0f));

    /**
     * The procedural-sky parameters, the original record flattened into one canonical constructor:
     * <ul>
     * <li>{@code voidA}/{@code voidB}: deep-space base colors along the horizon / the zenith;</li>
     * <li>{@code nebA}/{@code nebB}/{@code nebC}: nebula primary, secondary and third colors;</li>
     * <li>{@code haloColor}: equatorial halo color; {@code bandDir}: galaxy band direction;</li>
     * <li>{@code bandWidth}/{@code bandStr}: band width (wider when larger) and strength (0 = no band);</li>
     * <li>{@code nebScale}/{@code nebStr}: nebula noise frequency and strength (0 = no nebula);</li>
     * <li>{@code starScale}/{@code starDens}/{@code starBright}: star noise frequency (larger = smaller,
     * denser stars), density and brightness (0 = no stars);</li>
     * <li>{@code haloStr}: equatorial halo strength; {@code meteorStr}: meteor strength (0 = none);</li>
     * <li>{@code taiji}: taiji pattern scale, only used in mode 4;</li>
     * <li>{@code mode}: 0 deep-space galaxy, 1 cloud glow, 2 black hole, 3 Orient-Express night snow, 4 taiji.</li>
     * </ul>
     */
    public record Style(
            Vec3d voidA, Vec3d voidB,
            Vec3d nebA, Vec3d nebB, Vec3d nebC,
            Vec3d haloColor, Vec3d bandDir,
            float bandWidth, float bandStr, float nebScale, float nebStr,
            float starScale, float starDens, float starBright, float haloStr,
            float meteorStr, float taiji, float mode) {
    }

    private final Style style;

    SceneSkyboxType(Style style) {
        this.style = style;
    }

    /** The procedural-sky parameters of this type. / 该类型的程序化天空参数。 */
    public Style style() {
        return style;
    }

    /** Parses the wire name case-insensitively; null when the name is blank or unknown. / 大小写不敏感解析线上名称；空白或未知时为 null。 */
    public static @Nullable SceneSkyboxType parse(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String canonical = name.trim().toUpperCase(Locale.ROOT);
        for (SceneSkyboxType type : values()) {
            if (type.name().equals(canonical)) {
                return type;
            }
        }
        return null;
    }
}
