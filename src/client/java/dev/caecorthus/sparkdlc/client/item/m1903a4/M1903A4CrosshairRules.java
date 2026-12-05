package dev.caecorthus.sparkdlc.client.item.m1903a4;

import dev.caecorthus.sparkdlc.util.hitscan.HitscanLagRules;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/**
 * Pure, world-free decisions behind the M1903A4 target crosshair; {@link M1903A4CrosshairTargeting} only gathers the
 * inputs. Candidates pass public state only, so the hint never tells a hidden role, faction or trait veto apart; the
 * server decides every shot.
 * M1903A4 目标准星背后的纯逻辑判定，不访问世界；{@link M1903A4CrosshairTargeting} 只负责收集输入。候选者只按公开状态
 * 筛选，因此提示无法区分隐藏的职业、阵营或词条否决；每一枪都由服务端判定。
 */
public final class M1903A4CrosshairRules {
    private M1903A4CrosshairRules() {
    }

    /**
     * Whether the hint may light at all: a left click would fire now (owner 2026-12-05: left click fires, raised or
     * from the hip). That is the rifle in the main hand (it fires from the main hand only) of a player who is no
     * spectator, at least one round loaded, and no item cooldown running. Until 2026-12-05 the rifle fired when a
     * charge was released, and the hint lit only during the charge, which the item refused to start without a round
     * or during a cooldown; those two facts are asked here now. Raising the rifle is not asked: while the scope is
     * actually up it draws on the crosshair layer instead of the crosshair, so {@code scoped} keeps the hint dark, and
     * the hint shows from the hip and in views where the raised rifle is not scoped (third person).
     * 提示是否可以点亮：此刻左键会开火（所有者 2026-12-05：左键开火，举镜或腰射皆可）。即步枪在非旁观玩家的主手（只能主手
     * 开火）、至少装有一发子弹，且没有物品冷却在运行。2026-12-05 之前步枪在松开蓄力时开火，提示只在蓄力期间点亮，而没有子弹
     * 或冷却中时物品拒绝开始蓄力；这两项事实现在在此处询问。不询问是否举枪：真正开镜时瞄准镜在准星层代替准星绘制，因此
     * {@code scoped} 让提示保持熄灭；提示出现在腰射时，以及举枪但未开镜的视角（第三人称）。
     *
     * @param scoped the shared scope module is drawing this rifle's scope this frame / 本帧共享开镜模块正在绘制这把步枪的瞄准镜
     */
    public static boolean readyToFire(boolean rifleInMainHand, boolean spectator, boolean loaded, boolean coolingDown,
                                      boolean scoped) {
        return rifleInMainHand && !spectator && loaded && !coolingDown && !scoped;
    }

    /**
     * A player that may light the hint: Wathe's own gun-crosshair filter (alive, not spectator or creative, not
     * invisible), never the shooter and never an active Wraith (public synced state; the server never hits one).
     * 可点亮提示的玩家：Wathe 自身枪械准星的过滤（存活、非旁观或创造、未隐身），绝不是射手本人，也绝不是激活的冤魂（已同步的
     * 公开状态；服务端从不命中激活冤魂）。
     */
    public static boolean playerCandidate(boolean self, boolean alive, boolean aliveAndSurvival, boolean invisible,
                                          boolean activeWraith) {
        return !self && alive && aliveAndSurvival && !invisible && !activeWraith;
    }

    /**
     * A live, visible Magician puppet lights the hint as its copied player would; leaving it dark would tell a puppet
     * from a real player. / 存活且可见的魔术师皮套与其复制的玩家一样点亮提示；若皮套不亮，就能把皮套与真玩家区分开。
     */
    public static boolean puppetCandidate(boolean alive, boolean removed, boolean invisible) {
        return alive && !removed && !invisible;
    }

    /**
     * The candidate whose volumes the ray {@code eye..end} (already cut at the first block) enters first; a volume
     * holding the eye counts as distance 0. {@code null} when the ray enters none. A player's volumes are its vanilla
     * box, or with health mode on its body-part boxes ({@code PlayerHitVolumes.current}), as the server pick's are.
     * 射线 {@code eye..end}（已在第一个方块处截断）最先进入其体积的候选者；包含眼睛的体积距离记为 0。射线未进入任何体积时为
     * {@code null}。玩家的体积是其原版碰撞箱，健康模式开启时是其身体部位箱体（{@code PlayerHitVolumes.current}），与服务端
     * 选取一致。
     */
    public static <T> @Nullable T nearest(Vec3d eye, Vec3d end, List<T> candidates, Function<T, List<Box>> volumes) {
        T nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (T candidate : candidates) {
            double distance = HitscanLagRules.entryDistanceSquared(eye, end, volumes.apply(candidate));
            if (distance >= 0.0 && distance < nearestDistance) {
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        return nearest;
    }
}
