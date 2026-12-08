package dev.caecorthus.sparkdlc.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPresentation;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.EntityTrackerEntry;
import net.minecraft.server.network.PlayerAssociatedNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/**
 * Map-wide tracking of a glowing Rival Blades duellist (server, vanilla target, default remap; the Seeker remote
 * precedent): while {@link RivalBladesPresentation#tracksMapWide} holds, every other player of the world tracks the
 * duellist whatever the distance and view distance, so its outline (drawn by the client from the synced duel table) can
 * show across the map. Wathe's {@code canBeSpectated} rule still applies inside that predicate. Any other entity or
 * viewer falls through to vanilla; once the predicate stops holding, the next re-evaluation (a section change or
 * {@link RivalBladesPresentation#refreshTracking}) restores the distance rule.
 * 发光的对立双刃决斗者的全图追踪（服务端、原版目标、默认重映射；沿用搜寻者遥控的先例）：只要
 * {@link RivalBladesPresentation#tracksMapWide} 成立，本世界其他每名玩家都会无视距离与视距追踪该决斗者，使其描边（由客户端
 * 依据同步的决斗表绘制）能在全图显示。该判定内仍遵守 Wathe 的 {@code canBeSpectated} 规则。其他实体或观察者交给原版处理；判定
 * 不再成立后，下一次重新评估（跨越区块段或 {@link RivalBladesPresentation#refreshTracking}）恢复距离规则。
 *
 * <p>Coexists with the Seeker, Black Raven crow and remote-viewpoint tracker mixins on the same method: each HEAD inject
 * cancels only for its own entity and viewer. / 与搜寻者、黑羽鸦乌鸦与远程视点在同一方法上的追踪 mixin 共存：每个 HEAD 注入
 * 只对自己的实体与观察者取消。</p>
 */
@Mixin(targets = "net.minecraft.server.world.ServerChunkLoadingManager$EntityTracker")
public abstract class RivalDuelTrackingMixin {
    @Shadow
    @Final
    Entity entity;

    @Shadow
    @Final
    EntityTrackerEntry entry;

    @Shadow
    @Final
    private Set<PlayerAssociatedNetworkHandler> listeners;

    @Inject(
            method = "updateTrackedStatus(Lnet/minecraft/server/network/ServerPlayerEntity;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$trackDuellistMapWide(ServerPlayerEntity player, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayerEntity duellist)
                || !RivalBladesPresentation.tracksMapWide(duellist, player)) {
            return;
        }
        if (listeners.add(player.networkHandler)) {
            entry.startTracking(player);
        }
        ci.cancel();
    }
}
