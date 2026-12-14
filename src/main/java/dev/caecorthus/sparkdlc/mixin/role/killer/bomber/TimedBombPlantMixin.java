package dev.caecorthus.sparkdlc.mixin.role.killer.bomber;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.killer.bomber.TimedBombService;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;
import org.agmas.noellesroles.item.TimedBombItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner 2026-12-14 (炸弹客平调): NoellesRoles' timed bomb
 * planting a bomb on a player ({@code TimedBombItem#useOnEntity} calling {@code BomberPlayerComponent#placeBomb}, its
 * only call, on the server) is a use of the item and an attachment. After the original call the planter's timed bomb
 * cools down 20 s and the bomb's owner may be paid for the attachment ({@link TimedBombService}). A pass of a beeping
 * bomb ({@code transferBomb}) is neither. The original is always called, so the Coroner's planting redirect and the
 * Fiend's ledger hook on {@code placeBomb} keep running. Server only (the call sits in the method's server branch).
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者 2026-12-14（炸弹客平调）：NoellesRoles 定时炸弹把炸弹放到
 * 玩家身上（服务端 {@code TimedBombItem#useOnEntity} 中对 {@code BomberPlayerComponent#placeBomb} 的唯一调用）既是一次物品使用，
 * 也是一次安装。原调用之后，放置者的定时炸弹冷却 20 秒，炸弹主人可因此次安装得到金币（{@link TimedBombService}）。传递滴滴响的炸弹
 * （{@code transferBomb}）两者都不是。原调用总会执行，因此验尸官的放置重定向与魔人记账在 {@code placeBomb} 上的钩子照常运行。
 * 仅服务端（该调用位于方法的服务端分支内）。
 */
@Mixin(TimedBombItem.class)
public abstract class TimedBombPlantMixin {
    @WrapOperation(
            method = "useOnEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/bomber/BomberPlayerComponent;placeBomb(Lnet/minecraft/entity/player/PlayerEntity;)V"
            ),
            require = 1,
            allow = 1
    )
    private void sparkdlc$plantIsAUse(BomberPlayerComponent target, PlayerEntity bomber, Operation<Void> original,
                                      @Local(argsOnly = true) PlayerEntity user,
                                      @Local(argsOnly = true) LivingEntity entity) {
        original.call(target, bomber);
        TimedBombService.afterUse(user);
        if (entity instanceof ServerPlayerEntity victim && target.hasBomb()) {
            TimedBombService.onAttached(victim, target.getBomberUuid());
        }
    }
}
