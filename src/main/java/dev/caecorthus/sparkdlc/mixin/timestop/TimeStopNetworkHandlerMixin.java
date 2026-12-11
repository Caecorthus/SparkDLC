/*
 * Derived from StarRailExpress ServerPacketBlocker at commit 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.mixin.timestop;

import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A frozen player's vanilla packets during a time stop (StarRailExpress {@code ServerPacketBlocker}): its move packets
 * are ignored, so the server keeps it where it stood and never teleports it back (no rubber-banding: its own client
 * does not move either); its drop and hand-swap actions are refused; and, since a player frozen mid-jump sends no
 * landing, vanilla's "flying is not enabled" counter is held at zero before each check so nobody is kicked for
 * floating through a 5 s stop (the static rope's precedent, {@code ServerPlayNetworkHandlerStaticRopeMixin}). Movers
 * and everyone outside a stop are untouched. Item, block and entity use and attacks are refused by the time stop's
 * interaction lock, action payloads by {@code TimeStopPayloadGuardMixin}.
 * 时停期间被冻结玩家的原版数据包（StarRailExpress {@code ServerPacketBlocker}）：忽略其移动包，服务端让其停在原地，也从不把它
 * 传送回去（不会回弹：它自己的客户端同样不移动）；拒绝其丢弃与换手动作；另外，跳到半空被冻结的玩家不会发送落地，因此在每次
 * 检查前把原版“未启用飞行”计数归零，没有人会因在 5 秒时停中悬空而被踢出（沿用静力绳的先例
 * {@code ServerPlayNetworkHandlerStaticRopeMixin}）。可行动者与时停之外的玩家不受影响。使用物品、方块、实体与攻击由时停的交互锁
 * 拒绝，动作数据包由 {@code TimeStopPayloadGuardMixin} 丢弃。
 *
 * <p>The same three hunks serve a player a registered hold rule holds ({@code TimeStopService#isHeld}, 2026-12-09).
 * 同样的三处也作用于被已登记的定身规则定住的玩家（{@code TimeStopService#isHeld}，2026-12-09）。</p>
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class TimeStopNetworkHandlerMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Shadow
    private int floatingTicks;

    @Inject(method = "onPlayerMove", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$holdFrozenPlayer(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        // HEAD also runs on the Netty thread before vanilla reschedules; decide only on the main-thread pass.
        // HEAD 也会在原版转交主线程前于网络线程执行；只在主线程那一次判定。
        if (player.getServerWorld().getServer().isOnThread() && TimeStopService.isHeld(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerAction", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseFrozenDropAndSwap(PlayerActionC2SPacket packet, CallbackInfo ci) {
        if (!player.getServerWorld().getServer().isOnThread()) {
            return;
        }
        PlayerActionC2SPacket.Action action = packet.getAction();
        if ((action == PlayerActionC2SPacket.Action.DROP_ITEM || action == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS
                || action == PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND) && TimeStopService.isHeld(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void sparkdlc$noFloatingKickWhileFrozen(CallbackInfo ci) {
        if (TimeStopService.isHeld(player)) {
            floatingTicks = 0;
        }
    }
}
