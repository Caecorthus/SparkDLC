package dev.caecorthus.sparkdlc.client.role.civilian.seeker;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Client seam: the owner's breaker-mark outline (plan §3.14). The mark target and countdown live only in the
 * owner-synced {@code sparkdlc:seeker_status}, so only the owner of the broken device can ever see it, whatever that
 * owner's role; the server alone decides who is marked. {@code always(MARK_COLOR, 95)} sits above the 90-level role outlines and below {@code skip()} (100), Black
 * Raven (101) and suppression (102). It is hidden while the target is a spectator, invisible to the viewer or
 * swallowed, while a trait hides the target, or while the viewer is swallowed. Nothing here names the target.
 * 客户端接缝：拥有者的损坏者标记描边（计划 §3.14）。标记目标与倒计时只存在于仅同步给拥有者的
 * {@code sparkdlc:seeker_status} 中，因此只有被打坏设备的拥有者本人能看到，不论其职业；由谁被标记完全由服务端决定。
 * {@code always(MARK_COLOR, 95)} 高于 90 级职业描边，低于 {@code skip()}（100）、黑鸦（101）与压制（102）。
 * 目标为旁观者、对观察者隐身或被吞噬、特质隐藏目标，或观察者自身被吞噬时不显示。这里从不显示目标名字。
 */
public final class SeekerMarkClientHooks {
    private static boolean registered;

    private SeekerMarkClientHooks() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(SeekerMarkClientHooks::sparkdlc$markHighlight);
    }

    @Nullable
    private static GetInstinctHighlight.HighlightResult sparkdlc$markHighlight(Entity target) {
        if (!(target instanceof PlayerEntity targetPlayer) || !SparkDlcServerConnection.isConfirmedServer()) {
            return null;
        }
        UUID markTarget = SeekerClientState.markTarget();
        if (markTarget == null || !markTarget.equals(targetPlayer.getUuid())) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || viewer == targetPlayer) {
            return null;
        }
        boolean shows = SeekerInstinctRules.showsMark(markTarget, SeekerClientState.markRemainingTicks(),
                targetPlayer.getUuid(),
                GameFunctions.isPlayerSpectatingOrCreative(targetPlayer),
                targetPlayer.isInvisible() || targetPlayer.isInvisibleTo(viewer),
                NoellesTaotieSeekerBridge.isSwallowed(targetPlayer),
                SparkTraitsApi.isInstinctHidden(viewer, targetPlayer),
                NoellesTaotieSeekerBridge.isSwallowed(viewer));
        return shows
                ? GetInstinctHighlight.HighlightResult.always(SeekerRules.MARK_COLOR, SeekerRules.MARK_OUTLINE_PRIORITY)
                : null;
    }
}
