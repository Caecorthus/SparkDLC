/*
 * Derived from StarRailExpress OraPunchManager and BowenBadgeItem at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.orafist;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.util.Identifier;

/**
 * Stable numbers and pure decisions of the Ora Fist (欧拉一拳; owner 2026-12-09: "右键进入攻击期间，对第一个打到的目标与自身
 * 绑定……目标无法移动并始终固定在你前方。6秒内右键攻击20次即可击杀目标。超时未完成则进入一半冷却（6秒），成功击杀进入冷却
 * 12秒"). Nothing here reads a role.
 * 欧拉一拳的稳定数值与纯判定（所有者 2026-12-09）。此处不读取任何职业。
 */
public final class OraFistRules {
    public static final Identifier ITEM_ID = SparkDlcItems.ORA_FIST_ID;

    /** Aim ray of a punch, eye to hit volume. / 出拳瞄准射线的长度（眼睛到命中体积）。 */
    public static final double RANGE = 4.0D;
    /** Growth of the hit volumes for the aim ray (the Taser's and the Rope's). / 瞄准射线的命中体积余量（与电击枪、绳索相同）。 */
    public static final double TARGET_BOX_EXPANSION = 0.2D;
    /** Punches that kill; the binding click is the first. / 击杀所需拳数；绑定的那一下算第一拳。 */
    public static final int PUNCHES_TO_KILL = 20;
    /** 6 s to land them, counted in server ticks so a time stop does not hold the count. / 6 秒内打完，按服务端刻计数，时停不会停住它。 */
    public static final int RUSH_TICKS = 6 * 20;
    /** Two punches are at least this far apart. / 两拳之间至少间隔这么多刻。 */
    public static final int MIN_PUNCH_INTERVAL_TICKS = 2;
    /** Item cooldown after the 20th punch. / 第 20 拳之后的物品冷却。 */
    public static final int KILL_COOLDOWN_TICKS = 12 * 20;
    /** Item cooldown after a rush that ran out. / 超时后的物品冷却。 */
    public static final int TIMEOUT_COOLDOWN_TICKS = 6 * 20;
    /** The bound player stands this far in front of the holder. / 被绑定的玩家站在持有者前方这么远。 */
    public static final double HOLD_DISTANCE = 1.6D;
    /** Steps the way to the hold spot is sampled in, so the bound player never goes through a wall. / 到固定点的路径采样步数。 */
    public static final int HOLD_STEPS = 8;
    /**
     * A sampled step of the way counts as standing on ground when some block collision lies within this many blocks
     * under the bound player's box; the way stops before the first step that has none, so he is never hung over a drop.
     * 路径上的一个采样步，只要被绑定玩家的碰撞箱下方这么多格之内存在方块碰撞，就算站在地面上；路径在第一个没有支撑的采样步之前
     * 停住，因此他绝不会被悬在落差之上。
     */
    public static final double HOLD_SUPPORT_DEPTH = 2.0D;
    /** A bound player further than this from his spot is put back. / 被绑定的玩家离固定点超过此距离（平方）就被放回。 */
    public static final double HOLD_TOLERANCE_SQUARED = 0.01D * 0.01D;
    /** The holder's action-bar line is refreshed this often. / 持有者动作栏提示的刷新间隔。 */
    public static final int STATUS_INTERVAL_TICKS = 2;

    public static final String RUSH_KEY = "message.sparkdlc.ora_fist.rush";
    public static final String BOUND_KEY = "message.sparkdlc.ora_fist.bound";
    public static final String TIMEOUT_KEY = "message.sparkdlc.ora_fist.timeout";
    public static final String RELEASED_KEY = "message.sparkdlc.ora_fist.released";

    private OraFistRules() {
    }

    /** What a rush's punch does. / 连打中的一拳产生的结果。 */
    public enum Punch {
        /** Too soon after the last one; nothing happens. / 距上一拳太近，什么都不发生。 */
        TOO_SOON,
        /** Counts; the rush goes on. / 计数，连打继续。 */
        COUNTED,
        /** The last one: the attack is struck. / 最后一拳：发动攻击。 */
        FINISHING
    }

    /** {@code ticksSinceLast} is in server ticks. / {@code ticksSinceLast} 以服务端刻计。 */
    public static Punch punch(int punchesSoFar, long ticksSinceLast) {
        if (ticksSinceLast < MIN_PUNCH_INTERVAL_TICKS) {
            return Punch.TOO_SOON;
        }
        return punchesSoFar + 1 >= PUNCHES_TO_KILL ? Punch.FINISHING : Punch.COUNTED;
    }

    /** Seconds left of the rush with one decimal, for the action-bar line. / 连打剩余秒数（一位小数），用于动作栏提示。 */
    public static String secondsLeft(int ticksLeft) {
        int tenths = Math.max(0, ticksLeft) / 2;
        return tenths / 10 + "." + tenths % 10;
    }

    /**
     * Which doors the fist opens, as StarRailExpress's lockpick branch does: a closed door that is neither blasted nor
     * jammed (either leaf), in a running round, when it is a train door or a small door that asks for a key. A small
     * door without a key opens by Wathe's own click.
     * 欧拉一拳能打开哪些门，与残月的开锁器分支相同：对局进行中，关着、未被炸开、（两扇门都）未被卡住的门，且它是列车门或需要钥匙的
     * 小门。不需要钥匙的小门由 Wathe 自己的点击打开。
     */
    public static boolean opensDoor(boolean open, boolean blasted, boolean jammed, boolean trainDoor,
                                    boolean requiresKey, boolean roundRunning) {
        return roundRunning && !open && !blasted && !jammed && (trainDoor || requiresKey);
    }
}
