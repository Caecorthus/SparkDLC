package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.trait.killer.combat.CloseQuartersService;
import dev.caecorthus.sparkdlc.trait.killer.combat.ForcedMeleeCooldownService;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerVeteranComponent;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Early locks precede replacement handlers; ordinary parry runs only after Wathe's range/player checks. */
@Mixin(value = KnifeStabPayload.Receiver.class, priority = 2200)
public abstract class CloseQuartersKnifeReceiverMixin {
    @Inject(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void sparkdlc$guardKnifePacket(KnifeStabPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayerEntity attacker = context.player();
        Entity target = attacker.getServerWorld().getEntityById(payload.target());
        if (LastEscapeService.isActive(attacker)
                || target instanceof ServerPlayerEntity victim && LastEscapeService.isActive(victim)
                || ForcedMeleeCooldownService.remainingTicks(attacker, WatheItems.KNIFE) > 0
                || !CloseQuartersService.consumeKnifeRelease(attacker)
                // After the release is consumed, the registered weapon-action blocks (the Decree Mage's 禁止使用刀具 /
                // 禁止使用物品), asked about the knife that stabs; the rule tells the attacker.
                // 松手被消耗之后，询问已登记的武器动作封锁（律令法师的“禁止使用刀具 / 物品”），针对出刀的那把刀；由规则提示攻击者。
                || dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi.refusesWeaponActionByRule(attacker,
                        !WatheKnife.PROFILE.matches(attacker.getMainHandStack())
                                && WatheKnife.PROFILE.matches(attacker.getOffHandStack())
                                ? attacker.getOffHandStack() : attacker.getMainHandStack())) ci.cancel();
    }

    @Inject(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "FIELD", target = "Ldev/doctor4t/wathe/cca/GameWorldComponent;KEY:Lorg/ladysnake/cca/api/v3/component/ComponentKey;"),
            cancellable = true, remap = false)
    private void sparkdlc$parryAcceptedKnife(KnifeStabPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayerEntity attacker = context.player();
        Entity target = attacker.getServerWorld().getEntityById(payload.target());
        // The stabbing knife is any Wathe knife of the blade profile: Wathe's, the Outlaw Knife or the Throwing Knife
        // (each a KnifeItem of its own whose stab is Wathe's); its own item carries the cooldown.
        // 出刺的刀是刀刃配置中的任意 Wathe 小刀：Wathe 的、亡命徒之刀或飞刀（各自是独立的 KnifeItem，刺击即 Wathe 的）；
        // 冷却记在它自己的物品上。
        ItemStack weapon = WatheKnife.PROFILE.matches(attacker.getMainHandStack())
                ? attacker.getMainHandStack() : attacker.getOffHandStack();
        // Only the ordinary Wathe path reaches this boundary; validated instant replacements run at HEAD.
        // 此处仅处理 Wathe 原始路径；已校验的瞬刀替换在 HEAD 接管，不套用普通冷却规则。
        if (!WatheKnife.PROFILE.matches(weapon)
                || attacker.getItemCooldownManager().isCoolingDown(weapon.getItem())) {
            ci.cancel();
            return;
        }
        if (GameWorldComponent.KEY.get(attacker.getWorld()).getRole(attacker) == WatheRoles.VETERAN
                && !PlayerVeteranComponent.KEY.get(attacker).hasStabUsesLeft()) return;
        if (target instanceof ServerPlayerEntity victim
                && CloseQuartersService.shouldCancelMeleeAttack(attacker, victim, weapon)) ci.cancel();
    }
}
