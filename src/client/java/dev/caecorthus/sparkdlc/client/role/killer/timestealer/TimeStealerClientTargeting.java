package dev.caecorthus.sparkdlc.client.role.killer.timestealer;

import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeTargetOcclusion;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.role.killer.timestealer.ClockGeometry;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeGiftWatchItem;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerClockItem;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/**
 * Client crosshair hint for the Clock. It reuses the server's {@code ClockGeometry} but filters candidates by public
 * state only, so the hint never reveals a hidden role, trait or faction veto; the server still decides every theft.
 * 时钟的客户端准星提示。复用服务端的 {@code ClockGeometry}，但只按公开状态过滤候选者，因此提示永远不会暴露隐藏的
 * 职业、词条或阵营否决；是否窃取始终由服务端决定。
 */
public final class TimeStealerClientTargeting {
    public static final Identifier TARGET_CROSSHAIR = Identifier.of("wathe", "hud/crosshair_target");

    private TimeStealerClientTargeting() {
    }

    /**
     * Ready Clock or Gift Watch in the main hand of the local player, a living participant of an ACTIVE round whatever
     * the role (the server's use gate reads no role either), with a visible player on the ray.
     * 本地玩家（ACTIVE 对局中的存活参与者，不论职业；服务端的使用判定同样不读取职业）主手持就绪的时钟或赠时怀表，
     * 且射线上有可见玩家。
     */
    public static boolean showsTargetCrosshair(ClientPlayerEntity player) {
        ItemStack stack = player.getMainHandStack();
        // Only our own items answer; any other held item leaves the chained crosshair value untouched.
        // 只处理自己的道具；手持其他物品时不改动串联的准星值。
        if (!(stack.getItem() instanceof TimeStealerClockItem || stack.getItem() instanceof TimeGiftWatchItem)
                || player.getItemCooldownManager().isCoolingDown(stack.getItem())
                || GameWorldComponent.KEY.get(player.getWorld()).getGameStatus()
                != GameWorldComponent.GameStatus.ACTIVE
                || !GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()) {
            return false;
        }
        PlayerEntity target = ClockGeometry.findTarget(player, TimeStealerRules.CLOCK_RANGE,
                player.clientWorld.getPlayers(), candidate -> candidate != player && isVisibleCandidate(candidate));
        // A target hidden by BEAR smoke does not light the hint (hint only). / 被 BEAR 烟雾挡住的目标不点亮提示（仅提示）。
        return target != null && !SmokeTargetOcclusion.hides(player, target);
    }

    /**
     * Same public filter as Wathe's own gun crosshair, plus the synced Wraith state: the server treats an active Wraith
     * as transparent to the Clock, and CONTEXT's Wraith rule skips it as an aim or crosshair target, so the hint never
     * lights on (and never locates) a Wraith hidden from this viewer.
     * 与 Wathe 自身枪械准星相同的公开过滤，外加已同步的冤魂状态：服务端对时钟而言视激活冤魂为透明，CONTEXT 的冤魂规则
     * 也把它跳过为瞄准或准星目标，因此提示绝不会在对本观察者隐藏的冤魂上亮起（也不会暴露其位置）。
     */
    static boolean isVisibleCandidate(PlayerEntity candidate) {
        return candidate.isAlive() && GameFunctions.isPlayerAliveAndSurvival(candidate) && !candidate.isInvisible()
                && !WraithClientState.isActive(candidate);
    }
}
