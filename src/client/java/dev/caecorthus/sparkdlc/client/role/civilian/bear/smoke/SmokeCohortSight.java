package dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke;

import dev.doctor4t.wathe.api.event.ShouldShowCohort;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Client-only: BEAR smoke does not hide a teammate's outline from a living participant (owner 2026-12-09:
 * "烟雾弹现在改成不再屏蔽对同阵营的本能边框", an exception to the 2026-11-05 rule that no faction sees instinct
 * through smoke). A teammate is another living participant whom Wathe's name label shows the viewer as cohort
 * ({@code ShouldShowCohort}, else both can use killer features, exactly as {@code RoleNameRenderer} decides), so the
 * smoke reveals nothing the label does not: killers, witches and every faction that shares its cohort keep each
 * other; a listener that hides the cohort (a disguise) hides it here too; civilians and neutrals have no cohort, so
 * an x-ray of theirs cannot tell who vanishes into smoke. Kept: no {@code hasOutline} veto
 * ({@code SmokeEntityOcclusion}), no body cull while the billboard fallback runs, and the per-pixel
 * {@code SmokeOutlineMask} leaves the teammate's silhouette whole, whatever asked for its outline (instinct, faction
 * colour, glowing), except within a few pixels of another body, which stay masked, and when the mask fails closed.
 * Labels and crosshair hints are unchanged ({@code SmokeLabelOcclusion}). Presentation only; nothing is sent.
 * 纯客户端：BEAR 烟雾不再对存活参与者遮挡队友的描边（所有者 2026-12-09：“烟雾弹现在改成不再屏蔽对同阵营的本能边框”，
 * 是 2026-11-05“任何阵营都不能透过烟用本能透视”规则的例外）。队友指 Wathe 名字标签向观察者显示为同伙的另一名存活参与者
 * （{@code ShouldShowCohort}，无人回答时为双方都能使用杀手功能，与 {@code RoleNameRenderer} 的判定完全一致），因此烟不会
 * 透露标签之外的信息：杀手、魔女以及所有共享同伙的阵营彼此保留；隐藏同伙的监听器（伪装）在此同样隐藏；平民与中立没有
 * 同伙，所以他们的透视无法借烟分辨谁消失了。保留的内容：没有 {@code hasOutline} 否决（{@code SmokeEntityOcclusion}），
 * 公告板兜底运行时不剔除身体，逐像素 {@code SmokeOutlineMask} 完整保留队友的剪影，不论描边因何而来（本能、阵营颜色、发光）；
 * 例外是紧挨其他身体的几个像素（仍被遮罩）以及遮罩失败即遮挡时。
 * 名字标签与准星提示不变（{@code SmokeLabelOcclusion}）。仅为显示，不发送任何数据。
 */
public final class SmokeCohortSight {
    private static volatile IntSet cohort = IntSets.EMPTY_SET;

    private SmokeCohortSight() {
    }

    /**
     * Any thread: whether smoke keeps {@code entity}'s outline for the local viewer. Only reads the published set,
     * which is empty without smoke.
     * 任意线程：烟是否为本地观察者保留 {@code entity} 的描边。只读取已发布的集合，没有烟时为空。
     */
    public static boolean keepsOutline(@Nullable Entity entity) {
        IntSet set = cohort;
        return !set.isEmpty() && entity != null && set.contains(entity.getId());
    }

    /**
     * Client thread, once per client tick while smoke exists ({@code SmokeEntityOcclusion#tick}): recomputes the
     * local viewer's teammates.
     * 客户端线程，有烟时每个客户端 tick 一次（{@code SmokeEntityOcclusion#tick}）：重新计算本地观察者的队友。
     */
    public static void refresh(@Nullable ClientWorld world, @Nullable ClientPlayerEntity viewer) {
        if (world == null || viewer == null) {
            clear();
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!game.isRunning() || !GameFunctions.isPlayerPlayingAndAlive(viewer)) {
            clear();
            return;
        }
        boolean viewerKiller = game.canUseKillerFeatures(viewer);
        IntOpenHashSet kept = null;
        for (PlayerEntity target : world.getPlayers()) {
            if (target == viewer || !GameFunctions.isPlayerPlayingAndAlive(target)) {
                continue;
            }
            ShouldShowCohort.CohortResult answer = ShouldShowCohort.EVENT.invoker().getCohortResult(viewer, target);
            if (shownAsCohort(answer == null ? null : answer.shouldShow(), viewerKiller,
                    game.canUseKillerFeatures(target))) {
                if (kept == null) {
                    kept = new IntOpenHashSet();
                }
                kept.add(target.getId());
            }
        }
        cohort = kept == null ? IntSets.EMPTY_SET : kept;
    }

    public static void clear() {
        cohort = IntSets.EMPTY_SET;
    }

    /**
     * Pure rule, Wathe's cohort line: a listener's answer wins; without one, both must use killer features.
     * 纯规则，即 Wathe 的同伙判定：监听器的回答优先；无人回答时双方都须能使用杀手功能。
     */
    public static boolean shownAsCohort(@Nullable Boolean listenerAnswer, boolean viewerKiller, boolean targetKiller) {
        return listenerAnswer != null ? listenerAnswer : viewerKiller && targetKiller;
    }
}
