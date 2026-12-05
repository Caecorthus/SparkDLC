package dev.caecorthus.sparkdlc.client.role.civilian.controlexpert;

import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeTargetOcclusion;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertRules;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertTargeting;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertTaserTargeting;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.TaserItem;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/**
 * Client crosshair hint for the Taser. It reuses the server's ray geometry and Marksman range but filters candidates
 * by public state only, so the hint can never reveal a hidden role, trait or faction veto; the server still decides
 * every hit, and players it treats as transparent may still light the hint.
 * 电击枪的客户端准星提示。复用服务端的射线几何与精确枪手射程，但只按公开状态过滤候选者，因此提示永远不会
 * 暴露隐藏的职业、词条或阵营否决；是否命中始终由服务端决定，服务端视为透明的玩家仍可能点亮提示。
 */
public final class TaserClientTargeting {
    public static final Identifier TARGET_CROSSHAIR = Identifier.of("wathe", "hud/crosshair_target");

    private TaserClientTargeting() {
    }

    /**
     * Ready Taser in the main hand of the local participant with a visible player on the ray. Owner 2026-11-30: use
     * never reads the role, so the hint follows the server's holder gate ({@link ControlExpertTargeting#isParticipant})
     * for whoever holds the Taser, a Control Expert or not.
     * 本地参与者主手持有就绪的电击枪且射线上有可见玩家。所有者 2026-11-30：使用从不读取职业，因此提示对任何持有电击枪
     * 的人都按服务端的持有者门槛（{@link ControlExpertTargeting#isParticipant}）显示，不论是否为控场专家。
     */
    public static boolean showsTargetCrosshair(ClientPlayerEntity player) {
        ItemStack stack = player.getMainHandStack();
        if (!(stack.getItem() instanceof TaserItem taser)
                || player.getItemCooldownManager().isCoolingDown(taser)
                || !ControlExpertTargeting.isParticipant(player)) {
            return false;
        }
        double range = ControlExpertRules.taserRange(SparkTraitsApi.getMarksmanRangeMultiplier(player));
        PlayerEntity target = ControlExpertTaserTargeting.findTarget(player, range, player.clientWorld.getPlayers(),
                TaserClientTargeting::isVisibleCandidate);
        // A target hidden by BEAR smoke does not light the hint (hint only). / 被 BEAR 烟雾挡住的目标不点亮提示（仅提示）。
        return target != null && !SmokeTargetOcclusion.hides(player, target);
    }

    /** Same public filter as Wathe's own gun crosshair. / 与 Wathe 自身枪械准星相同的公开过滤。 */
    static boolean isVisibleCandidate(PlayerEntity candidate) {
        return candidate.isAlive() && GameFunctions.isPlayerAliveAndSurvival(candidate) && !candidate.isInvisible();
    }
}
