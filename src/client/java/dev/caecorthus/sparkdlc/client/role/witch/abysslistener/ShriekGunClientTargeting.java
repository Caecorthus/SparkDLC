package dev.caecorthus.sparkdlc.client.role.witch.abysslistener;

import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeTargetOcclusion;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.gun.ShriekGunItem;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.gun.ShriekGunTargeting;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/**
 * Client crosshair hint for the Shriek Gun. It reuses the server's beam geometry with current boxes but filters
 * candidates by public state only, so the hint lights the same way for allies and enemies and never reveals a faction,
 * role, trait or veto; the server still decides every hit, and players it treats as transparent may still light it.
 * No role gate (owner 2026-11-30: use never reads the role, as the server's fire decision never does): the hint is the
 * gun's own aiming aid and lights for whoever holds it.
 * 啸音铳的客户端准星提示。复用服务端的射线几何（使用当前箱体），但只按公开状态过滤候选者，因此对队友和敌人的提示完全
 * 相同，永远不会暴露阵营、职业、词条或否决；是否命中始终由服务端决定，服务端视为透明的玩家仍可能点亮提示。
 * 不按职业限制（所有者 2026-11-30：使用从不读取职业，服务端的开火判定也从不读取）：提示是枪自身的瞄准辅助，
 * 谁持有就为谁点亮。
 */
public final class ShriekGunClientTargeting {
    public static final Identifier TARGET_CROSSHAIR = Identifier.of("wathe", "hud/crosshair_target");

    private ShriekGunClientTargeting() {
    }

    /**
     * Ready Shriek Gun in the local player's main hand, whatever the role, with a visible player on the beam, and only
     * where the server would fire a match shot ({@link OffMatchUse.Mode#MATCH}): an off-match holder's shot is
     * presentation only and hits nobody, so it gets no target hint.
     * 本地玩家（无论职业）主手持有就绪的啸音铳，且射线上有可见玩家；并且仅在服务端会打出对局射击
     * （{@link OffMatchUse.Mode#MATCH}）时才提示：对局外持有者的射击只有表现、不命中任何人，因此没有目标提示。
     */
    public static boolean showsTargetCrosshair(ClientPlayerEntity player) {
        ItemStack stack = player.getMainHandStack();
        if (!(stack.getItem() instanceof ShriekGunItem gun)
                || player.getItemCooldownManager().isCoolingDown(gun)) {
            return false;
        }
        if (OffMatchUse.mode(player, GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator())
                != OffMatchUse.Mode.MATCH) {
            return false;
        }
        PlayerEntity target = ShriekGunTargeting.findTarget(player, player.clientWorld.getPlayers(),
                ShriekGunClientTargeting::isVisibleCandidate);
        // A target hidden by BEAR smoke does not light the hint (hint only). / 被 BEAR 烟雾挡住的目标不点亮提示（仅提示）。
        return target != null && !SmokeTargetOcclusion.hides(player, target);
    }

    /** Same public filter as Wathe's own gun crosshair; no faction input. / 与 Wathe 自身枪械准星相同的公开过滤，不读取阵营。 */
    static boolean isVisibleCandidate(PlayerEntity candidate) {
        return candidate.isAlive() && GameFunctions.isPlayerAliveAndSurvival(candidate) && !candidate.isInvisible();
    }
}
