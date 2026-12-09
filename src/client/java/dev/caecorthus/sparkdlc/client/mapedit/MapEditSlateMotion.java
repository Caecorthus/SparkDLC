package dev.caecorthus.sparkdlc.client.mapedit;

import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * The small animation state of the workbench, kept out of the screen class: three channels follow
 * Slate Core 1.1.0's verified parameters — hover 140 ms, focus 160 ms, the fold chevron 160 ms,
 * entrances 220 ms with an 18 ms-per-row stagger capped at 200 ms, the more menu 140 ms sliding
 * 4 px, and dialogs 200 ms OUT_BACK rising 10 px. Every animation is reversible: retargeting
 * continues from the current eased value, never jumps. Nothing here owns a tick or a task; values
 * advance only while a frame is being drawn and hit tests reuse exactly those frame values.
 * 工作台的小型动效状态，独立于界面类：按 Slate Core 1.1.0 实测参数——hover 140ms、focus 160ms、
 * 折叠箭头 160ms、入场 220ms 且每行延迟 18ms 封顶 200ms、更多菜单 140ms 滑 4px、弹层 200ms OUT_BACK
 * 上浮 10px。所有动画可反转：改目标时从当前缓动值续走，绝不跳变。这里没有 tick 或任务；
 * 数值只在绘制帧内推进，命中检测复用同一帧值。
 */
public final class MapEditSlateMotion {
    /** One reversible eased channel, keyless and allocation-free. / 一条可反转缓动通道。 */
    public static final class Anim {
        private final double seconds;
        private final boolean back;
        private double start, target, value, elapsed;

        /** Creates a channel of {@code durationMs} milliseconds snapped to {@code initial}. / 创建并定格到初值的通道。 */
        public static Anim of(double initial, double durationMs) {
            return new Anim(initial, durationMs, false);
        }

        /** Same, with the OUT_BACK overshoot used by Slate's modals. / 同上，使用 Slate 模态的 OUT_BACK 过冲缓动。 */
        public static Anim back(double initial, double durationMs) {
            return new Anim(initial, durationMs, true);
        }

        private Anim(double initial, double durationMs, boolean back) {
            if (!(durationMs > 0) || !Double.isFinite(durationMs)) throw new IllegalArgumentException("duration");
            this.seconds = durationMs / 1000.0;
            this.back = back;
            snap(initial);
        }

        public double get() { return value; }
        public double target() { return target; }
        /** Seconds travelled since the last retarget, for the row stagger. / 距上次改目标的秒数。 */
        public double elapsed() { return elapsed; }
        /** True while the channel is still travelling. / 通道仍在行进。 */
        public boolean active() { return elapsed < seconds && start != target; }

        /** Snaps the channel to {@code to} with no travel. / 无行程定格。 */
        public void snap(double to) {
            if (!Double.isFinite(to)) throw new IllegalArgumentException("value");
            start = target = value = to;
            elapsed = seconds;
        }

        /** Retargets the channel, continuing from the current eased value. / 改目标并从当前缓动值续走。 */
        public void set(double to) {
            if (!Double.isFinite(to)) throw new IllegalArgumentException("value");
            if (to == target) return;
            start = value;
            target = to;
            elapsed = 0;
        }

        /** Advances by {@code deltaSeconds} of frame time. / 按帧时间推进。 */
        public double advance(double deltaSeconds) {
            if (!Double.isFinite(deltaSeconds) || deltaSeconds < 0 || !active()) return value;
            elapsed = Math.min(seconds, elapsed + deltaSeconds);
            double t = elapsed / seconds;
            double eased = back ? easeOutBack(t) : easeOutCubic(t);
            value = start + (target - start) * eased;
            if (elapsed == seconds) value = target;
            return value;
        }
    }

    public static double easeOutCubic(double t) {
        return 1 - Math.pow(1 - Math.max(0, Math.min(1, t)), 3);
    }

    /** Slate's modal overshoot: c1 = 1.70158. / Slate 模态过冲缓动。 */
    public static double easeOutBack(double t) {
        double clamped = Math.max(0, Math.min(1, t)) - 1;
        return 1 + 2.70158 * clamped * clamped * clamped + 1.70158 * clamped * clamped;
    }

    public static int mix(int from, int to, double progress) {
        double t = Math.max(0, Math.min(1, progress));
        int a = (int) (((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t);
        int r = (int) (((from >>> 16) & 0xFF) + (((to >>> 16) & 0xFF) - ((from >>> 16) & 0xFF)) * t);
        int g = (int) (((from >>> 8) & 0xFF) + (((to >>> 8) & 0xFF) - ((from >>> 8) & 0xFF)) * t);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Multiplies only the alpha channel of {@code color}, used for entrance fades. / 只乘透明通道。 */
    public static int scaledAlpha(int color, double factor) {
        int alpha = (int) (((color >>> 24) & 0xFF) * Math.max(0, Math.min(1, factor)));
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    /** Native text treats alpha 0..3 as an omitted alpha byte (fully opaque). / 原生绘字器会把0..3当成未提供透明度。 */
    public static boolean textVisible(int color) { return (color >>> 24) >= 4; }

    /** One continuous content transform for rows, captions and native inputs. / 行、说明与原生输入共用连续内容变换。 */
    public static double contentOffset(double entrance, double scroll) { return entrance - scroll; }

    /** Snap only raster glyphs to the physical pixel grid, preserving smooth panel geometry. / 仅对字形对齐物理像素。 */
    public static double snapPixel(double coordinate, double density) {
        return Math.rint(coordinate * density) / density;
    }

    // ------------------------------------------------------------- hover channels keyed by row identity

    /**
     * One hover channel per row identity: rows are rebuilt every frame of content state, so the key is
     * the stable action string plus the zone, never the row instance. Channels settle at 0 or 1 and are
     * pruned once idle, so the map stays bounded. / 按行身份的 hover 通道：行随内容状态重建，
     * 键用稳定的 action+zone 而非行实例；通道归位后修剪，表保持有界。
     */
    public static final class Hovers {
        private final Map<String, Anim> channels = new HashMap<>();
        private final java.util.Set<String> touched = new java.util.HashSet<>();

        /** Marks the start of a frame's hover accounting. / 标记一帧 hover 统计开始。 */
        public void beginFrame() {
            touched.clear();
        }

        /** Ends the frame: channels nothing hovered this frame fade back out. / 结束一帧：未被触碰的通道淡出。 */
        public void endFrame() {
            for (Map.Entry<String, Anim> entry : channels.entrySet()) {
                if (!touched.contains(entry.getKey()) && entry.getValue().get() > 0) entry.getValue().set(0);
            }
        }

        /** The current hover progress (0..1) of {@code key}. / 某键当前 hover 进度。 */
        public double value(String key) {
            Anim channel = channels.get(key);
            return channel == null ? 0 : channel.get();
        }

        /** Retargets the channel of {@code key} toward hovered or not, continuing mid-flight. / 改目标、中途续走。 */
        public void target(String key, boolean hovered) {
            target(key, hovered, 140);
        }

        /** Same, with an explicit channel duration — the focus channel uses Slate's 160 ms. / 同上，显式时长。 */
        public void target(String key, boolean hovered, double durationMs) {
            Anim channel = channels.get(key);
            if (channel == null) {
                if (!hovered) return;
                channel = Anim.of(0, durationMs);
                channels.put(key, channel);
            }
            channel.set(hovered ? 1 : 0);
            touched.add(key);
        }

        /** Advances every travelling channel once per frame and prunes settled cold ones. / 每帧推进并修剪。 */
        public void advance(double deltaSeconds) {
            channels.values().removeIf(channel -> {
                channel.advance(deltaSeconds);
                return !channel.active() && channel.get() == 0;
            });
        }
    }

    // ------------------------------------------------------------- entrance channels per surface zone

    /**
     * One entrance clock per zone, driven purely by elapsed time: the base row takes 220 ms OUT_CUBIC,
     * each following index adds an 18 ms delay capped at 200 ms, so the clock itself runs 420 ms and
     * every row reaches exactly 1 by the end — no row is ever stranded mid-fade when the channel
     * settles. Replays happen only when the zone is reset explicitly (first build or a real page
     * switch); ordinary rebuilds keep the same clock. / 每个区域一个纯时间驱动的入场时钟：
     * 首行 220ms OUT_CUBIC，后续每索引延迟 18ms 封顶 200ms，时钟总长 420ms——所有行最终精确到达 1，
     * 通道定格不会把任何行留在半途。重播仅发生在显式 reset 后；常规重建共用同一时钟。
     */
    public static final class Entries {
        /** Total clock span: the 220 ms base animation plus the full 200 ms stagger budget. / 时钟总长。 */
        public static final double CLOCK_SECONDS = 0.42;

        private final Map<String, Anim> channels = new HashMap<>();

        private static Anim started() {
            // The channel must actually travel: a bare Anim.of(0, ...) has start == target and would
            // never advance, so the entrance begins with an explicit target. / 通道必须真实行进。
            Anim channel = Anim.of(0, CLOCK_SECONDS * 1000);
            channel.set(1);
            return channel;
        }

        /** Starts or restarts the entrance of {@code zone}. / 开始或重播某区域入场。 */
        public void start(String zone) {
            channels.put(zone, started());
        }

        /** Ensures the entrance exists without replaying a finished one. / 无入场记录则开始，绝不重播已完成的。 */
        public void ensure(String zone) {
            channels.computeIfAbsent(zone, ignored -> started());
        }

        /** Drops the entrance so the next ensure replays it — the explicit page-switch hook. / 丢弃入场使下次重播。 */
        public void reset(String zone) {
            channels.remove(zone);
        }

        /** Age of the zone clock in seconds; 0 before the first ensure. / 区域时钟秒龄。 */
        private double age(String zone) {
            Anim channel = channels.get(zone);
            return channel == null ? CLOCK_SECONDS : channel.elapsed();
        }

        /** Base-row entrance progress (0..1); 1 when the zone has no running clock. / 区域首行入场进度。 */
        public double progress(String zone) {
            if (!channels.containsKey(zone)) return 1;
            return easeOutCubic(Math.min(1, age(zone) / 0.22));
        }

        /** Slate's per-row entrance stagger: 18 ms per index, capped at 200 ms of delay; every row
         * completes within the 420 ms clock. / Slate 逐项入场延迟：每索引 18ms 封顶 200ms，420ms 内全部完成。 */
        public double rowProgress(String zone, int index) {
            if (!channels.containsKey(zone)) return 1;
            double delay = Math.min(0.2, index * 0.018);
            double progress = Math.max(0, Math.min(1, (age(zone) - delay) / 0.22));
            return easeOutCubic(progress);
        }

        /** Advances every zone once per frame. / 每帧推进全部区域。 */
        public void advance(double deltaSeconds) {
            for (Anim channel : channels.values()) channel.advance(deltaSeconds);
        }
    }

    // ------------------------------------------------------------- keyed fold chevrons

    /**
     * One chevron rotation channel per foldable row, keyed like the hover channels. 0 points right
     * (collapsed), 1 points down (expanded); the 160 ms travel can reverse mid-way. / 每行一个箭头
     * 旋转通道：0 向右（收起）、1 向下（展开），160ms 行程可中途反转。
     */
    public static final class Chevrons {
        private final Map<String, Anim> channels = new HashMap<>();

        public void target(String key, boolean expanded) {
            channels.computeIfAbsent(key, ignored -> Anim.of(expanded ? 1 : 0, 160)).set(expanded ? 1 : 0);
        }

        /** Creates the channel snapped to its resting state, so untouched rows never animate in. / 首次即定格。 */
        public double value(String key, boolean expanded) {
            Anim channel = channels.computeIfAbsent(key, ignored -> Anim.of(expanded ? 1 : 0, 160));
            channel.set(expanded ? 1 : 0);
            return channel.get();
        }

        public void advance(double deltaSeconds) {
            channels.values().forEach(channel -> channel.advance(deltaSeconds));
        }

        /** Prunes keys outside {@code alive}, e.g. rooms that no longer exist. / 修剪不存在对象的键。 */
        public void retain(java.util.Set<String> alive) {
            channels.keySet().retainAll(alive);
        }
    }

    private final Hovers hovers = new Hovers();
    private final Entries entries = new Entries();
    private final Chevrons chevrons = new Chevrons();
    private final Anim menuOpen = Anim.of(1, 140);
    private final Anim dialogOpen = Anim.back(1, 200);
    private final Anim backdrop = Anim.of(1, 160);

    public Hovers hovers() { return hovers; }
    public Entries entries() { return entries; }
    public Chevrons chevrons() { return chevrons; }
    public Anim menuOpen() { return menuOpen; }
    public Anim dialogOpen() { return dialogOpen; }
    public Anim backdrop() { return backdrop; }

    /** Advances every channel once per frame; hit tests of the same frame reuse exactly these values. /
     * 每帧统一推进一次；同帧命中检测复用这些值。 */
    public void advance(double deltaSeconds) {
        hovers.advance(deltaSeconds);
        entries.advance(deltaSeconds);
        chevrons.advance(deltaSeconds);
        menuOpen.advance(deltaSeconds);
        dialogOpen.advance(deltaSeconds);
        backdrop.advance(deltaSeconds);
    }
}
