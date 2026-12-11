package dev.caecorthus.sparkdlc.client.role.civilian.priest;

/**
 * The switch between the two day times a client world's properties can report while the Priest's fast-forward runs:
 * the drawn one (stored + offset, the default) and the stored one, which {@code ClientWorld#tickTime} needs for its
 * read-then-write ({@code PriestSkyTimeTickMixin} sets it, {@code PriestSkyTimeMixin} asks it). Client thread only.
 * 神父快进期间客户端世界属性可报告的两种昼夜时间之间的开关：绘制用的（保存值 + 偏移，默认）与保存的原值；后者供
 * {@code ClientWorld#tickTime} 的“先读后写”使用（由 {@code PriestSkyTimeTickMixin} 设置，{@code PriestSkyTimeMixin} 读取）。仅客户端线程。
 */
public final class PriestSkyTime {
    private static boolean readsStored;

    private PriestSkyTime() {
    }

    public static boolean readsStored() {
        return readsStored;
    }

    public static void readStored(boolean value) {
        readsStored = value;
    }
}
