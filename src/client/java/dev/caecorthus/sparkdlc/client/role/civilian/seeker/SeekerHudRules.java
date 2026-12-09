package dev.caecorthus.sparkdlc.client.role.civilian.seeker;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerCarState;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.util.TickTime;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure presentation rules for the owner-only Seeker status line (plan §3.18): the car while it is out (deployed with
 * its battery, or swallowed), camera count and mark countdown, joined by the separator key. A car in hand has no
 * segment: its "ready" and "cooldown Ns (reason)" states were the {@code seeker_car} item's cooldown, and owner
 * 2026-12-09 took item cooldowns out of the bottom-right corner, which shows active-skill cooldowns only; the car's
 * cooldown stays on its hotbar slot (and in the console screen's car row). It never carries a player name. Colours are
 * opaque ARGB. Visibility follows the Control Expert HUD gates plus "hidden while the CCTV/possession overlay shows".
 * 仅拥有者可见的搜寻者状态行的纯展示规则（计划 §3.18）：已投入使用的小车（已部署及其电量，或被吞下）、摄像头数量与标记
 * 倒计时，以分隔符键连接。小车在手中时没有片段：“就绪”与“冷却 N 秒（原因）”两种状态是 {@code seeker_car} 物品的冷却，
 * 所有者 2026-12-09 决定物品冷却不再显示在右下角，右下角统一只显示主动技能的冷却；小车的冷却仍显示在它的快捷栏格子上
 * （以及控制台界面的小车一行）。从不包含任何玩家名字。颜色为不透明 ARGB。可见性沿用控场专家 HUD 的门槛，另加
 * “CCTV/附身叠加层显示时隐藏”。
 */
public final class SeekerHudRules {
    public static final String CAR_DEPLOYED_KEY = "hud.sparkdlc.seeker.car.deployed";
    public static final String CAR_SWALLOWED_KEY = "hud.sparkdlc.seeker.car.swallowed";
    public static final String CAMERA_COUNT_KEY = "hud.sparkdlc.seeker.camera.count";
    public static final String CAMERA_NONE_KEY = "hud.sparkdlc.seeker.camera.none";
    public static final String MARK_KEY = "hud.sparkdlc.seeker.mark";
    public static final String SEPARATOR_KEY = "hud.sparkdlc.seeker.separator";
    public static final String BATTERY_LOW_KEY = "hud.sparkdlc.seeker.battery.low";
    public static final String BATTERY_CRITICAL_KEY = "hud.sparkdlc.seeker.battery.critical";

    public static final int BASE_COLOR = 0xFF000000 | SeekerRules.COLOR;
    /** Grey of the "no camera" segment. / “无摄像头”片段的灰色。 */
    public static final int COOLDOWN_COLOR = 0xFFAAAAAA;
    public static final int SWALLOWED_COLOR = 0xFFB07ACC;
    public static final int WARNING_COLOR = 0xFFFFAA00;
    public static final int CRITICAL_COLOR = 0xFFFF5555;
    public static final int MARK_COLOR = 0xFF000000 | SeekerRules.MARK_COLOR;
    public static final int SEPARATOR_COLOR = 0xFF777777;
    public static final int RIGHT_PADDING = 5;
    public static final int BOTTOM_PADDING = 5;
    /** Half the vanilla hotbar width (182 / 2). / 原版快捷栏宽度的一半（182 / 2）。 */
    public static final int HOTBAR_HALF_WIDTH = 91;
    /** Horizontal gap kept from the hotbar. / 与快捷栏保持的水平间距。 */
    public static final int HOTBAR_GAP = 4;
    /**
     * Bottom offset of the lifted line: above Wathe's stamina row (top at height - 39) and its cooldown number, + 2px.
     * 抬升后状态行的底部偏移：位于 Wathe 体力行（顶端为 height - 39）及其冷却数字之上，再留 2 像素。
     */
    public static final int LIFTED_BOTTOM_OFFSET = 41;

    private SeekerHudRules() {
    }

    /**
     * Owner-only snapshot of the synced status. The car item's cooldown is not part of it (see the class comment).
     * 同步状态的拥有者快照。不包含小车物品的冷却（见类注释）。
     */
    public record Snapshot(SeekerCarState carState, int battery, int cameraCount, int markTicks) {
    }

    /**
     * One coloured part of the line; {@code args} are {@link Integer}s.
     * 状态行中的一个着色片段；{@code args} 均为 {@link Integer}。
     */
    public record Segment(String key, List<Object> args, int color) {
        public Segment {
            args = List.copyOf(args);
        }
    }

    /** Whole seconds, rounded up, never negative. / 向上取整的整秒数，不为负。 */
    public static int seconds(int ticks) {
        return TickTime.ceilSeconds(ticks);
    }

    /**
     * HUD gates: a confirmed SparkDLC server, HUD not hidden (F1), Wathe's own HUD showing, a living holder of device
     * state ({@code SeekerClientState.holdsDeviceState}, whatever the role), and no remote view or its overlay on screen.
     * HUD 门槛：已确认的 SparkDLC 服务端、HUD 未隐藏（F1）、Wathe 自身 HUD 正在显示、存活且持有设备状态的玩家
     * （{@code SeekerClientState.holdsDeviceState}，不问职业），且没有遥控视角或其叠加层。
     */
    public static boolean visible(boolean confirmedServer, boolean hudHidden, boolean watheHud, boolean deviceHolder,
                                  boolean playingAndAlive, boolean remoteOverlayActive) {
        return confirmedServer && !hudHidden && watheHud && deviceHolder && playingAndAlive && !remoteOverlayActive;
    }

    /** Battery segment colour: critical, warning or normal. / 电量片段颜色：危急、警告或正常。 */
    public static int batteryColor(int battery) {
        int clamped = SeekerRules.clampBattery(battery);
        if (SeekerRules.isBatteryCritical(clamped)) {
            return CRITICAL_COLOR;
        }
        return SeekerRules.isBatteryWarning(clamped) ? WARNING_COLOR : BASE_COLOR;
    }

    /**
     * The line's segments, without separators; empty when there is nothing to report (no car out, no camera, no
     * mark), and then the line is not drawn at all. A car in hand ({@code READY}, cooling down or not) adds no segment,
     * exactly like no car: the item's cooldown is shown on its hotbar slot (owner 2026-12-09, see the class comment).
     * 状态行的片段（不含分隔符）；没有任何可报告内容（没有投入使用的小车、无摄像头、无标记）时为空，此时整行不绘制。
     * 小车在手中（{@code READY}，无论是否冷却）与没有小车一样不产生片段：物品的冷却显示在它的快捷栏格子上
     * （所有者 2026-12-09，见类注释）。
     */
    public static List<Segment> segments(Snapshot snapshot) {
        List<Segment> segments = new ArrayList<>(4);
        switch (snapshot.carState()) {
            case DEPLOYED -> {
                int battery = SeekerRules.clampBattery(snapshot.battery());
                int color = batteryColor(battery);
                segments.add(new Segment(CAR_DEPLOYED_KEY, List.of(battery), color));
                if (SeekerRules.isBatteryCritical(battery)) {
                    segments.add(new Segment(BATTERY_CRITICAL_KEY, List.of(), color));
                } else if (SeekerRules.isBatteryWarning(battery)) {
                    segments.add(new Segment(BATTERY_LOW_KEY, List.of(), color));
                }
            }
            case SWALLOWED -> segments.add(new Segment(CAR_SWALLOWED_KEY, List.of(), SWALLOWED_COLOR));
            case READY, NONE -> {
            }
        }
        boolean hasMark = snapshot.markTicks() > 0;
        boolean hasCamera = snapshot.cameraCount() > 0;
        if (segments.isEmpty() && !hasCamera && !hasMark) {
            return List.of();
        }
        segments.add(hasCamera
                ? new Segment(CAMERA_COUNT_KEY, List.of(snapshot.cameraCount()), BASE_COLOR)
                : new Segment(CAMERA_NONE_KEY, List.of(), COOLDOWN_COLOR));
        if (hasMark) {
            segments.add(new Segment(MARK_KEY, List.of(seconds(snapshot.markTicks())), MARK_COLOR));
        }
        return List.copyOf(segments);
    }

    /**
     * Left x of the right-aligned line; never negative so the car segment stays readable on very narrow screens.
     * 右对齐文本的左侧 x；不为负，使极窄屏幕上小车片段仍可读。
     */
    public static int lineX(int screenWidth, int textWidth) {
        return Math.max(0, screenWidth - RIGHT_PADDING - textWidth);
    }

    /**
     * Whether a line starting at {@code lineX} would reach into the centred hotbar column.
     * 从 {@code lineX} 开始的状态行是否会伸入居中的快捷栏列。
     */
    public static boolean overlapsHotbar(int screenWidth, int lineX) {
        return lineX < screenWidth / 2 + HOTBAR_HALF_WIDTH + HOTBAR_GAP;
    }

    /**
     * Top y of the bottom-anchored line. A line wide enough to reach the hotbar column is lifted above the hotbar,
     * Wathe's stamina row and its cooldown number instead of being drawn over the hotbar items.
     * 底部对齐文本的顶部 y。宽到会伸入快捷栏列的状态行会被抬升到快捷栏、Wathe 体力行及其冷却数字之上，
     * 而不是覆盖在快捷栏物品上。
     */
    public static int lineY(int screenWidth, int screenHeight, int lineX, int fontHeight) {
        int bottomOffset = overlapsHotbar(screenWidth, lineX) ? LIFTED_BOTTOM_OFFSET : BOTTOM_PADDING;
        return screenHeight - bottomOffset - fontHeight;
    }
}
