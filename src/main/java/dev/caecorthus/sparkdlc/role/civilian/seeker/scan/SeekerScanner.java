package dev.caecorthus.sparkdlc.role.civilian.seeker.scan;

/**
 * The two scanning gadgets of the Seeker (owner 2026-12-16) and their numbers. Both work in a rhythm: every
 * {@link #periodTicks} a scan of {@link #SCAN_TICKS} begins, the first one as soon as the gadget is in place, until
 * {@link #lifeTicks} is over.
 * 搜寻者的两种探测道具（所有者 2026-12-16）及其数值。两者按节奏工作：每隔 {@link #periodTicks} 开始一次持续
 * {@link #SCAN_TICKS} 的探测，装好后立即开始第一次，直到 {@link #lifeTicks} 结束。
 */
public enum SeekerScanner {
    /** 侦查器: 8 blocks through walls, every 3 s for 10 s. / 侦查器：半径 8 格、无视阻挡，每 3 秒一次，持续 10 秒。 */
    RECON(8.0D, false, 3 * 20, 10 * 20, 0.4F),
    /** 探测装置: 4 blocks in line of sight, every 5 s for 30 s. / 探测装置：半径 4 格、会被阻挡，每 5 秒一次，持续 30 秒。 */
    DETECTOR(4.0D, true, 5 * 20, 30 * 20, 0.25F);

    /** One scan lasts 2 s. / 一次探测持续 2 秒。 */
    public static final int SCAN_TICKS = 2 * 20;

    private final double radius;
    private final boolean needsSight;
    private final int periodTicks;
    private final int lifeTicks;
    private final float size;

    SeekerScanner(double radius, boolean needsSight, int periodTicks, int lifeTicks, float size) {
        this.radius = radius;
        this.needsSight = needsSight;
        this.periodTicks = periodTicks;
        this.lifeTicks = lifeTicks;
        this.size = size;
    }

    /** Scan radius in blocks. / 探测半径（格）。 */
    public double radius() {
        return radius;
    }

    /** Whether blocks stop the scan. / 方块是否会挡住探测。 */
    public boolean needsSight() {
        return needsSight;
    }

    /** Edge of the entity box in blocks. / 实体碰撞箱边长（格）。 */
    public float size() {
        return size;
    }

    /** {@code age}: ticks since the gadget was set. / {@code age}：装好之后经过的刻数。 */
    public boolean isOver(int age) {
        return age >= lifeTicks;
    }

    public boolean isScanning(int age) {
        return !isOver(age) && age % periodTicks < SCAN_TICKS;
    }

    public boolean startsScan(int age) {
        return !isOver(age) && age % periodTicks == 0;
    }
}
