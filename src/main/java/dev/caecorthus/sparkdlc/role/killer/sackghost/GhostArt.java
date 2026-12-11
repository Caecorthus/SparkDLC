/*
 * Derived from StarRailExpress GhostArt and SackGhostRules at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;

import java.util.Arrays;
import java.util.List;

/**
 * The eight ghost arts (诡物), in StarRailExpress's order: the stage whose draw pool first holds the art and the base
 * SAN of one of its drains (before the x1.3 of every drain). Each art is one item, {@code sparkdlc:ghost_art_<id>},
 * that works for whoever holds it (iron rule): the stage only decides what the Sack Ghost's draw can hand out, an art
 * has no stage gate of its own.
 * 八种诡物，沿用 StarRailExpress 的顺序：抽取池首次包含该诡物的阶段，以及它单次削减的基础 SAN（未乘每次削减都有的 1.3）。
 * 每种诡物是一件物品 {@code sparkdlc:ghost_art_<id>}，谁持有谁就能用（铁令）：阶段只决定布袋鬼能抽到什么，诡物自身没有阶段门槛。
 */
public enum GhostArt {
    /** 鬼遮眼: 32 SAN and 3 s of blindness with no attacks or item use, around the aimed spot. / 瞄准点周围 32 SAN 并遮眼 3 秒。 */
    VEIL("veil", 1, 32, false),
    /** 推走: 20 SAN and a shove away from the holder, within 7 blocks. / 7 格内 20 SAN 并推离持有者。 */
    PUSH("push", 1, 20, false),
    /** 隐身: 15 s unseen; once per round from the draw, never consumed. / 隐身 15 秒；每局只能抽到一次，从不消耗。 */
    SHROUD("shroud", 1, 0, false),
    /** 替身草人: a decoy that chases and pounces for 35 SAN and a root. / 追击并扑中的草人：35 SAN 并定身。 */
    EFFIGY("effigy", 2, 35, false),
    /** 回响: a dash, then a return within 8 s that drains 24 SAN around the origin. / 位移后 8 秒内返回，原点周围 24 SAN。 */
    ECHO("echo", 2, 24, false),
    /** 怨声: a 5 s aura, 8 SAN per second and a growing slow. / 5 秒光环：每秒 8 SAN 并逐渐减速。 */
    WAIL("wail", 3, 8, false),
    /** 寄生: 5 SAN per second for 15 s on one target, executed at 0. / 单体 15 秒每秒 5 SAN，归零处决。 */
    PARASITE("parasite", 3, 5, true),
    /** 夺魄: pulls one target to the holder, 30 SAN and a root. / 把单个目标拉到身前：30 SAN 并定身。 */
    SEIZE("seize", 4, 30, true);

    private final String id;
    private final int stage;
    private final int baseSan;
    private final boolean singleTarget;
    private final Identifier itemId;

    GhostArt(String id, int stage, int baseSan, boolean singleTarget) {
        this.id = id;
        this.stage = stage;
        this.baseSan = baseSan;
        this.singleTarget = singleTarget;
        this.itemId = SparkDLC.id("ghost_art_" + id);
    }

    /** Lower-case name used in ids. / 用于 id 的小写名称。 */
    public String id() {
        return id;
    }

    /** The first stage whose draw pool holds this art (1..4). / 抽取池首次包含该诡物的阶段（1..4）。 */
    public int stage() {
        return stage;
    }

    /** Base SAN of one drain (one pulse for Wail and Parasite); 0 for Shroud. / 单次削减（怨声与寄生为单次脉冲）的基础 SAN。 */
    public int baseSan() {
        return baseSan;
    }

    /**
     * Whether the art picks one player (Parasite, Seize): such a cast asks the faction core as a single-target skill
     * ({@code SackGhostTargets.ART_DIRECT_ACTION_ID}).
     * 该诡物是否点选单个玩家（寄生、夺魄）：这类施放以单体技能的身份询问阵营核心。
     */
    public boolean singleTarget() {
        return singleTarget;
    }

    /** Registry id of the art's item, {@code sparkdlc:ghost_art_<id>}. / 诡物物品的注册 id。 */
    public Identifier itemId() {
        return itemId;
    }

    /** The item's name key, also the art's display name. / 物品名称键，也是诡物的显示名。 */
    public String nameKey() {
        return "item.sparkdlc.ghost_art_" + id;
    }

    /** Every art whose stage is reached at {@code stage}. / {@code stage} 阶段已达到的全部诡物。 */
    public static List<GhostArt> unlocked(int stage) {
        return Arrays.stream(values()).filter(art -> art.stage <= stage).toList();
    }

    /**
     * {@link #unlocked}, minus Shroud once a Shroud was drawn this round; the other arts can be drawn again.
     * {@link #unlocked} 去掉本局已抽到过的隐身；其余诡物可重复抽取。
     */
    public static List<GhostArt> drawPool(int stage, boolean shroudDrawn) {
        return Arrays.stream(values()).filter(art -> art.stage <= stage && (art != SHROUD || !shroudDrawn)).toList();
    }
}
