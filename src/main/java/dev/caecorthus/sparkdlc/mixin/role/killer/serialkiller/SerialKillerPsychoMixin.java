package dev.caecorthus.sparkdlc.mixin.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolGuardService;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolHotbar;
import dev.doctor4t.wathe.api.event.PsychoModeEvents;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import org.agmas.noellesroles.Noellesroles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 旧版 Wathe 没有 PsychoModeProfile；这里仅对连环杀手分流 start/stop，
 * 其它职业继续使用 Wathe 原版球棒疯魔，避免改变全局行为。
 */
@Mixin(PlayerPsychoComponent.class)
public abstract class SerialKillerPsychoMixin {
    @Shadow @Final private PlayerEntity player;
    @Shadow public int psychoTicks;
    @Shadow public int armour;
    // Wathe's stopPsycho reads this to undo the psychosActive counter and to report ON_PSYCHO_END.
    // Wathe 的 stopPsycho 依据此字段回退 psychosActive 计数并上报 ON_PSYCHO_END 的类型。
    @Shadow private PsychoType psychoType;
    @Shadow public abstract void sync();
    @Shadow public abstract void setPsychoTicks(int ticks);

    /**
     * Wathe 原版只会在 clientTick 中把疯魔者切回球棒；连环杀手已经不再持有球棒，
     * 因此必须在组件 tick 中对主手连环手枪做同等的强制选槽。这样即使客户端本地
     * 预测切槽，下一帧也会恢复；服务端也会持续纠正任何绕过普通选槽包的修改。
     */
    @Inject(method = "clientTick", at = @At("HEAD"))
    private void sparkdlc$forceSerialPistolClientSlot(CallbackInfo ci) {
        if (!isSerialKiller(player) || this.psychoTicks <= 0) return;
        int pistolSlot = SerialPistolHotbar.findSerialPistolSlot(player.getInventory());
        if (pistolSlot >= 0 && player.getInventory().selectedSlot != pistolSlot) {
            player.getInventory().selectedSlot = pistolSlot;
        }
    }

    @Inject(method = "serverTick", at = @At("HEAD"))
    private void sparkdlc$forceSerialPistolServerSlot(CallbackInfo ci) {
        if (!isSerialKiller(player) || this.psychoTicks <= 0) return;
        if (!(player instanceof net.minecraft.server.network.ServerPlayerEntity serverPlayer)) return;
        int pistolSlot = SerialPistolHotbar.findSerialPistolSlot(player.getInventory());
        if (pistolSlot >= 0 && player.getInventory().selectedSlot != pistolSlot) {
            player.getInventory().selectedSlot = pistolSlot;
            serverPlayer.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(pistolSlot));
        }
    }

    @Inject(method = "startPsycho(Ldev/doctor4t/wathe/api/event/PsychoType;)Z", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$startSerialKiller(PsychoType type, CallbackInfoReturnable<Boolean> cir) {
        if (player.getWorld().isClient || !isSerialKiller(player)) return;

        // 真实副手必须为空；主手枪必须能放入一个快捷栏空槽，否则不启动疯魔。
        if (!player.getOffHandStack().isEmpty()) {
            cir.setReturnValue(false);
            return;
        }
        int hotbarSlot = findEmptyHotbarSlot(player);
        if (hotbarSlot < 0) {
            cir.setReturnValue(false);
            return;
        }

        player.getInventory().setStack(hotbarSlot, SparkDlcItems.serialPistol().getDefaultStack());
        player.getInventory().setStack(40, SparkDlcItems.serialLeftPistol().getDefaultStack());
        player.getInventory().selectedSlot = hotbarSlot;
        // Record the type exactly like Wathe's startPsycho, so a VISIBLE_QUIET / SILENT stop does not
        // decrement a counter it never raised and ON_PSYCHO_END reports the real type.
        // 与 Wathe 原版 startPsycho 一样记录类型：否则 VISIBLE_QUIET / SILENT 结束时会扣减从未增加的计数，
        // ON_PSYCHO_END 也会报告错误类型。
        this.psychoType = type;
        this.psychoTicks = dev.doctor4t.wathe.game.GameConstants.PSYCHO_TIMER;
        this.armour = dev.doctor4t.wathe.game.GameConstants.PSYCHO_MODE_ARMOUR;
        setPsychoTicks(this.psychoTicks);
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (type.tracksCounter) game.setPsychosActive(game.getPsychosActive() + 1);
        if (player instanceof net.minecraft.server.network.ServerPlayerEntity serverPlayer) {
            PsychoModeEvents.ON_PSYCHO_START.invoker().onPsychoStart(serverPlayer, type);
        }
        player.playerScreenHandler.sendContentUpdates();
        // selectedSlot 是玩家实体字段，直接在服务端赋值不会自动产生快捷栏同步包。
        // 商店启动疯魔时必须主动通知客户端切到连环手枪，否则客户端仍停留在购买前的物品。
        if (player instanceof net.minecraft.server.network.ServerPlayerEntity serverPlayer) {
            serverPlayer.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(hotbarSlot));
        }
        cir.setReturnValue(true);
    }

    /**
     * Every psycho end of the Serial Killer (timer, killPlayer, reset) takes back the pair this psycho handed out, from
     * where the start above seated it: the left pistol in the off hand and the main pistol in the hotbar slot the
     * psycho lock holds ({@link SerialPistolGuardService#takeBackPsychoPair}). Wathe calls {@code stopPsycho} outside
     * psycho too (every reset), which finds no seated pair and takes nothing. Any other pistol the Serial Killer
     * carries (one bought, looted or given) is an item like anyone's and stays (owner 2026-12-02). The client copy
     * follows the server sync. A holder of any other role keeps the pistols when a psycho of theirs ends (owner
     * 2026-11-30: never taken out of someone else's inventory, a role change included); a death or the round end is
     * handled by the guard sweep.
     * 连环杀手每次疯魔结束（计时结束、killPlayer、重置）都收回这次疯魔发放的那一对，位置即上面开始时就位之处：副手里的左持枪，
     * 以及疯魔选槽锁所在快捷栏位里的主手枪（{@link SerialPistolGuardService#takeBackPsychoPair}）。Wathe 在疯魔之外也会调用
     * {@code stopPsycho}（每次重置），那时没有就位的一对，什么也不收。连环杀手身上的其他手枪（买来的、搜到的或别人给的）和任何人
     * 的物品一样，留在身上（负责人 2026-12-02）。客户端副本随服务端同步移除。其他身份的持有者在自己的疯魔结束时保留手枪
     * （负责人 2026-11-30：不再从别人的背包里收走，转职也一样）；死亡或局终由防护清扫处理。
     */
    @Inject(method = "stopPsycho", at = @At("HEAD"))
    private void sparkdlc$removeSerialKillerWeapons(CallbackInfo ci) {
        if (player.getWorld().isClient || !isSerialKiller(player)) return;
        SerialPistolGuardService.takeBackPsychoPair(player);
    }

    @Unique private static boolean isSerialKiller(PlayerEntity player) {
        return GameWorldComponent.KEY.get(player.getWorld()).isRole(player, Noellesroles.SERIAL_KILLER);
    }

    @Unique private static int findEmptyHotbarSlot(PlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) if (player.getInventory().getStack(slot).isEmpty()) return slot;
        return -1;
    }
}
