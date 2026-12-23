package dev.caecorthus.sparkdlc.role.jiahao.sphinxhao;

import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Side-neutral 嘉豪病毒 targeting (Specter model): the nearest player hit by the crosshair ray within
 * {@link SphinxHaoRules#INFECT_RANGE} blocks, in line of sight, that passes the Specter's public side-neutral filter
 * {@link SpecterRules#isMarkable} (never the caster; a living, non-spectator, non-creative participant, so never a Rift
 * Gate occupant or a swallowed player; not invisible; not an active Wraith; not hidden from the caster's instinct by a
 * trait). A HUD may name exactly this player. Unlike the Specter, the server checks selection vetoes only after
 * picking, together with infection and faction rules. A refused target is never swapped for the one behind it.
 * 两端通用的嘉豪病毒选目标（幽魂模式）：准星射线 {@link SphinxHaoRules#INFECT_RANGE} 格内、视线可见、且通过幽魂公开两端通用
 * 过滤 {@link SpecterRules#isMarkable} 的最近玩家（不是施法者；存活、非旁观、非创造的参与者，因此不会是裂隙门内或被吞下的
 * 玩家；未隐身；不是激活冤魂；未被词条对施法者本能隐藏）。HUD 可以点名的正是该玩家。与幽魂不同，服务端仅在选定目标后
 * 才检查感染状态、选择否决与阵营规则。被拒绝的目标不会换成其身后的玩家。
 */
public final class SphinxHaoTargeting {
    private SphinxHaoTargeting() {
    }

    public static @Nullable PlayerEntity findInfectTarget(PlayerEntity caster) {
        return DirectSkillTargeting.nearestOnRay(caster, SphinxHaoRules.INFECT_RANGE,
                (viewer, target) -> SpecterRules.isMarkable(viewer, target) && viewer.canSee(target));
    }
}
