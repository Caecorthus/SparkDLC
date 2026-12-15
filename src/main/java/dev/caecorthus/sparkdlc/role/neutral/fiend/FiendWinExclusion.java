package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenSettlement;
import dev.caecorthus.sparkdlc.role.neutral.cat.SchrodingersCatSettlement;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanSettlement;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoWinService;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySettlement;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Owner decision D1: a dormant Fiend is invisible to every "last one standing" count, so a win or moment that waits
 * for everyone else to die never waits for an unkillable Fiend. Plan v2 §3.3 (2026-10-21): the Black Raven is never
 * alive for settlement either, so the same wrapped counts also skip a living raw Black Raven
 * ({@link BlackRavenSettlement}), and neither is a living Stowaway (owner 2026-11-02, {@link StowawaySettlement}) or
 * an untransformed Schrödinger's Cat (owner 2026-11-03, {@link SchrodingersCatSettlement}); the class name is kept.
 * This mod's own counts call
 * {@link FiendParticipation#isDormantFiend} and {@link BlackRavenSettlement#isExcluded} directly; the NoellesRoles
 * counts (Jester moment, Corrupt Cop, Taotie swallow-all, and the shared moment-trigger counter) reach this through
 * {@code mixin/fiend/} wrappers around their per-player alive check. A moment Fiend and every other player keep the
 * host's own answer, so each wrapped count is unchanged when none of those players is alive.
 * 所有者决定 D1：休眠魔人对所有“最后存活者”计数都不可见，因此等待其他人全部死亡的胜利或时刻不会等待无法击杀的魔人。
 * 计划 v2 §3.3（2026-10-21）：黑羽鸦在结算中同样永不算存活，因此这些被包装的计数也跳过存活的原始黑羽鸦
 * （{@link BlackRavenSettlement}），存活的偷渡客（所有者 2026-11-02，{@link StowawaySettlement}）与未转化的薛定谔之猫（所有者 2026-11-03，
 * {@link SchrodingersCatSettlement}）同样不计入；类名保持不变。本模组自身的计数直接调用 {@link FiendParticipation#isDormantFiend}
 * 与 {@link BlackRavenSettlement#isExcluded}；NoellesRoles 的计数（小丑时刻、黑警、饕餮吞尽、以及时刻触发共用计数器）
 * 通过 {@code mixin/fiend/} 对其逐人存活判断的包装接入此处。时刻中的魔人与其他所有玩家保持宿主原本的结果，因此没有
 * 存活的上述玩家时，每个被包装的计数都不变。
 */
public final class FiendWinExclusion {
    private FiendWinExclusion() {
    }

    /**
     * Keeps the host's alive answer, except that a dormant Fiend, the Black Raven, the Stowaway, an untransformed
     * Schrödinger's Cat, a Charon with no Lost Souls and a Koko (owner 2026-12-13, {@link KokoWinService}) never
     * count. Dead players skip every lookup.
     * 保留宿主的存活判断结果，唯独休眠魔人、黑羽鸦、偷渡客、未转化的薛定谔之猫、没有迷失灵魂的卡戎以及可可（所有者 2026-12-13，
     * {@link KokoWinService}）永不计入。已死亡玩家不会
     * 进行这些判断。
     */
    public static boolean countsAsAlive(boolean hostAlive, @Nullable PlayerEntity player) {
        return hostAlive && !FiendParticipation.isDormantFiend(player) && !BlackRavenSettlement.isExcluded(player)
                && !StowawaySettlement.isExcluded(player) && !SchrodingersCatSettlement.isExcluded(player)
                && !FerrymanSettlement.isExcluded(player) && !KokoWinService.isExcluded(player);
    }
}
