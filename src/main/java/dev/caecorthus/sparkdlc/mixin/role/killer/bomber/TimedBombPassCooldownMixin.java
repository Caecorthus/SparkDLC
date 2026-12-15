package dev.caecorthus.sparkdlc.mixin.role.killer.bomber;

import dev.caecorthus.sparkdlc.role.killer.bomber.TimedBombService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner 2026-12-14 (炸弹客平调): NoellesRoles' 3 s pass
 * cooldown never shortens the timed bomb's plant cooldown ({@link TimedBombService}). It writes that 3 s over the item
 * cooldown in two places, both covered here: on the receiver of a pass ({@code transferBomb}) and on a carrier whose
 * bomb starts beeping ({@code serverTick}). What each write cut off is held while the player carries the bomb, and
 * shown again as soon as a living carrier no longer has it: at the end of a pass for the passer, and at the end of
 * every bomb tick (a bomb that went off without killing, as the Conscience trait's, or one removed any other way).
 * Server only (both methods run on the server).
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者 2026-12-14（炸弹客平调）：NoellesRoles 的 3 秒传递冷却
 * 从不缩短定时炸弹的放置冷却（{@link TimedBombService}）。它在两处把这 3 秒写进物品冷却，这里都覆盖到了：传递的接手者
 * （{@code transferBomb}），以及炸弹开始滴滴响的携带者（{@code serverTick}）。每次写入截掉的部分在玩家带着炸弹期间保存，一旦
 * 活着的携带者不再带着它就重新显示：传出者在传递结束时，其余情形在每个炸弹刻结束时（爆炸却没炸死人，如善良天赋的炸弹，或以其他
 * 方式被移除的炸弹）。仅服务端（两个方法都在服务端执行）。
 */
@Mixin(value = BomberPlayerComponent.class, remap = false)
public abstract class TimedBombPassCooldownMixin {
    @Shadow
    @Final
    private PlayerEntity player;

    @Shadow
    private boolean hasBomb;

    @Shadow
    private boolean isBeeping;

    @Unique
    private int sparkdlc$receiverCooldownBeforePass;

    @Unique
    private int sparkdlc$cooldownBeforeBeep = -1;

    @Inject(method = "transferBomb", at = @At("HEAD"))
    private void sparkdlc$captureReceiverCooldown(PlayerEntity target, CallbackInfo ci) {
        sparkdlc$receiverCooldownBeforePass = target == null || target.getWorld().isClient ? 0
                : ExactItemCooldowns.remainingTicks(target, ModItems.TIMED_BOMB);
    }

    /** TAIL: the pass went through (every refusal returns earlier). / TAIL：传递已完成（每种拒绝都提前返回）。 */
    @Inject(method = "transferBomb", at = @At("TAIL"))
    private void sparkdlc$holdReceiverCooldownAndRestorePasser(PlayerEntity target, CallbackInfo ci) {
        TimedBombService.holdThroughPass(target, sparkdlc$receiverCooldownBeforePass);
        sparkdlc$receiverCooldownBeforePass = 0;
        TimedBombService.restorePlantCooldown(player);
    }

    @Inject(method = "serverTick", at = @At("HEAD"))
    private void sparkdlc$captureCooldownBeforeBeep(CallbackInfo ci) {
        sparkdlc$cooldownBeforeBeep = hasBomb && !isBeeping && !player.getWorld().isClient
                ? ExactItemCooldowns.remainingTicks(player, ModItems.TIMED_BOMB) : -1;
    }

    @Inject(method = "serverTick", at = @At("RETURN"))
    private void sparkdlc$holdOrRestoreAfterTick(CallbackInfo ci) {
        if (sparkdlc$cooldownBeforeBeep >= 0 && hasBomb && isBeeping) {
            // The bomb started beeping this tick and NoellesRoles wrote its 3 s. / 炸弹本刻开始滴滴响，NoellesRoles 写入了 3 秒。
            TimedBombService.holdThroughPass(player, sparkdlc$cooldownBeforeBeep);
        }
        sparkdlc$cooldownBeforeBeep = -1;
        TimedBombService.restorePlantCooldown(player);
    }
}
