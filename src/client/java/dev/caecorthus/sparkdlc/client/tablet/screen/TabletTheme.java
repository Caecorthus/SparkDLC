package dev.caecorthus.sparkdlc.client.tablet.screen;

import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.TabletFeature;
import org.jetbrains.annotations.Nullable;

/**
 * Colour tokens of the "Nightline" tablet UI. Pure client presentation; nothing here reaches the server.
 * “Nightline” 平板界面的颜色令牌。纯客户端表现层，不会影响服务端。
 *
 * <p>All colours are non-premultiplied ARGB ints.
 * 所有颜色均为非预乘 ARGB 整数。</p>
 */
public final class TabletTheme {
    public static final int BACKDROP = 0x9A05070A;
    public static final int DEVICE = 0xFF0B0D12;
    public static final int DEVICE_RIM_TOP = 0xFF3A4150;
    public static final int CAMERA = 0xFF1A1E27;
    public static final int CAMERA_HIGHLIGHT = 0xFF2B3342;
    public static final int SCREEN_TOP = 0xFF131722;
    public static final int SCREEN_BOTTOM = 0xFF0B0D12;
    public static final int RAIL_TINT = 0x40000000;

    public static final int SURFACE = 0xFF181C25;
    public static final int SURFACE_HOVER = 0xFF20252F;
    public static final int SURFACE_RAISED = 0xFF1C212B;
    public static final int SURFACE_SUNKEN = 0xFF101319;
    public static final int LOCKED_BADGE = 0xFF262B35;
    public static final int HAIRLINE = 0x17FFFFFF;
    public static final int FAINT = 0x14FFFFFF;

    public static final int TEXT = 0xFFEEF1F6;
    public static final int TEXT_2 = 0xFF9CA4B2;
    public static final int TEXT_3 = 0xFF626A79;

    public static final int SUCCESS = 0xFF3DD68C;
    public static final int WARNING = 0xFFF5A524;
    public static final int DANGER = 0xFFF2555A;
    public static final int WARNING_INK = 0xFF1A1206;
    public static final int WHITE = 0xFFFFFFFF;
    // Stand-in disc behind "?" for anonymous senders/actors. 匿名发送者/操作者“?”头像的底色圆盘。
    public static final int ANONYMOUS_DISC = 0xFF2A303B;

    public record Accent(int base, int pale, int deep) {
    }

    public static final Accent POLICE = new Accent(0xFF4C9BFF, 0xFFB6D6FF, 0xFF2E6BD6);
    public static final Accent KILLER = new Accent(0xFFF2555A, 0xFFFFB9BB, 0xFFBF363C);
    public static final Accent WITCH = new Accent(0xFFB07CFF, 0xFFDDC9FF, 0xFF8550E0);
    /**
     * Public proximity channel: open-air green, a touch cooler and deeper than SUCCESS so status ticks stay readable.
     * 公共近距离频道：户外绿，比 SUCCESS 略冷略深，使状态勾选仍可区分。
     */
    public static final Accent PUBLIC = new Accent(0xFF2FBF71, 0xFFAEEBC8, 0xFF1C8A4F);
    /**
     * Team fight channel: teammate green, after the green ({@code 55FF55}) the mode outlines teammates in, pulled
     * towards lime so it stays apart from the public channel's emerald and the medical shop's mint (an Operator sees all
     * three), and deep enough that white labels stay readable.
     * 团队战频道：队友绿，取自该模式勾勒队友的绿色（55FF55），并偏向黄绿，以便与公共频道的翠绿、医疗商城的薄荷绿区分
     * （干员会同时看到这三者），底色足够深，使白色文字清晰可读。
     */
    public static final Accent TEAM = new Accent(0xFF62C63A, 0xFFC6F0B0, 0xFF3F9420);
    public static final Accent NONE = new Accent(0xFF7A8394, 0xFFBCC3CF, 0xFF4F5766);
    /**
     * Door monitor (Attendant door log): surveillance cyan, kept apart from the channel hues and from the
     * success/warning/danger colours the log rows use. Frames a holder whose only content is the door log.
     * 房门监控（乘务员房门记录）：监控青色，与各频道色及记录行使用的成功/警告/危险色区分。用于只有房门记录的持有者的外框。
     */
    public static final Accent MONITOR = new Accent(0xFF2EC4C9, 0xFFA9ECEE, 0xFF1C8C93);
    /**
     * Bomber drone link: fuse orange, warmer than WARNING and clear of the killer red, so drone cards, the connect
     * button and a feature-only Bomber's frame read as "drones" whatever channel surrounds them.
     * 炸弹客无人机链路：引信橙，比 WARNING 更暖、与杀手红区分；无人机卡片、连接按钮与仅有无人机功能的炸弹客外框
     * 无论处于哪个频道都呈现为“无人机”。
     */
    public static final Accent DRONE = new Accent(0xFFFF8A3D, 0xFFFFCFAE, 0xFFD0601C);
    /**
     * Killer sabotage: live-wire yellow, kept apart from the killer red and the drone orange, so the sabotage page reads
     * as "the train's power" whatever channel surrounds it.
     * 杀手破坏：带电的黄色，与杀手红、无人机橙区分，使破坏页无论处于哪个频道都呈现为「列车电力」。
     */
    public static final Accent SABOTAGE = new Accent(0xFFF2C14E, 0xFFFCE7B0, 0xFFC4922A);
    /**
     * 泽渡可可's live page: her lavender ({@code B5AFE2}) as the pale tone over a deeper violet base, so a white label on
     * the start button stays readable.
     * 泽渡可可的直播页：以她的淡紫色（B5AFE2）为浅色调、更深的紫罗兰为底色，使开播按钮上的白字仍清晰可读。
     */
    public static final Accent LIVE = new Accent(0xFF8C7FE0, 0xFFB5AFE2, 0xFF6656C2);
    /**
     * The medical shop: clinical mint, bluer than the public channel's open-air green and greener than the door monitor's
     * cyan, deep enough that the white "Buy" label stays readable.
     * 医疗商城：诊所薄荷绿，比公共频道的户外绿偏蓝、比房门监控的青色偏绿，底色足够深，使白色“购买”字样清晰可读。
     */
    public static final Accent MEDICAL = new Accent(0xFF3FB58A, 0xFFB6EBD3, 0xFF2A8A66);

    /**
     * The Conductor's power monitor: switchboard lime, clear of the sabotage yellow, the public and medical greens and
     * the success/warning/danger colours its rows use.
     * 列车长的配电监控：配电盘的青柠色，与破坏黄、公共频道与医疗的绿色以及各行使用的成功/警告/危险色区分。
     */
    public static final Accent POWER = new Accent(0xFFB5D94A, 0xFFE1F0B0, 0xFF7FA024);

    private TabletTheme() {
    }

    public static Accent accentFor(@Nullable TabletChannel channel) {
        if (channel == null) {
            return NONE;
        }
        return switch (channel) {
            case POLICE -> POLICE;
            case KILLER -> KILLER;
            case WITCH -> WITCH;
            case TEAM -> TEAM;
            case PUBLIC -> PUBLIC;
        };
    }

    /** Accent of a feature section, independent of the channel. 功能分区的强调色，与频道无关。 */
    public static Accent accentFor(TabletFeature feature) {
        return switch (feature) {
            case DOOR_LOG -> MONITOR;
            case DRONE -> DRONE;
            case SABOTAGE -> SABOTAGE;
            // Granted only with the police network, so the holder is never feature-only; the network's own blue.
            // 只随义警网络授予，持有者不会是“仅功能”；使用该网络自身的蓝色。
            case CAMERAS -> POLICE;
            case LIVE -> LIVE;
            case MEDICAL -> MEDICAL;
            case POWER_MONITOR -> POWER;
        };
    }

    /** Replaces the alpha byte (clamped to 0..255). 替换 alpha 字节（限制在 0..255）。 */
    public static int withAlpha(int color, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    /** Scales the existing alpha by {@code factor} (clamped to 0..1). 按系数缩放现有 alpha。 */
    public static int multiplyAlpha(int color, float factor) {
        if (factor >= 1f) {
            return color;
        }
        if (!(factor > 0f)) {
            return color & 0x00FFFFFF;
        }
        int a = Math.round((color >>> 24) * factor);
        return (a << 24) | (color & 0x00FFFFFF);
    }

    /** Per-channel ARGB lerp; {@code t} is clamped to 0..1. 按通道线性插值 ARGB，t 限制在 0..1。 */
    public static int mix(int a, int b, float t) {
        if (!(t > 0f)) {
            return a;
        }
        if (t >= 1f) {
            return b;
        }
        int aa = a >>> 24;
        int ar = (a >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF;
        int ab = a & 0xFF;
        int ba = b >>> 24;
        int br = (b >> 16) & 0xFF;
        int bg = (b >> 8) & 0xFF;
        int bb = b & 0xFF;
        int oa = Math.round(aa + (ba - aa) * t);
        int or = Math.round(ar + (br - ar) * t);
        int og = Math.round(ag + (bg - ag) * t);
        int ob = Math.round(ab + (bb - ab) * t);
        return (oa << 24) | (or << 16) | (og << 8) | ob;
    }
}
