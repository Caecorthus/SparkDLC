package dev.caecorthus.sparkdlc.mixin.role.civilian.demonhunter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterPistolRules;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.demonhunter.DemonHunterShootC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * NoellesRoles' Demon Hunter pistol as an attack: its one {@code killPlayer} (reached only for a frenzied target or a
 * Jester out of stasis, after NoellesRoles' own strip of one psycho layer) is struck through {@code Attacks.strike}
 * (2026-12-03, mode parity) as a shot of {@link DemonHunterPistolRules#SHOT_DAMAGE} on the part the shooter's look
 * strikes, with that very call, arguments and all, as its kill ({@code item.gun.GunBodyShot}): on the pool where it
 * covers the target, the kill itself elsewhere and for a target reached through a stand-in. The pool's psycho armour shield
 * then takes the second layer as the kill did, so one shot still costs a frenzied target two layers. Everything else
 * of the receiver is as before: the HEAD guards, the target lookups, the bullet refund {@code @Inject} at this same
 * call (it runs before the hit), NoellesRoles' Jester refund after it, the cooldown. Class-level {@code remap = false}
 * (Wathe / NoellesRoles members only).
 * 作为一次攻击的 NoellesRoles 猎魔枪：它唯一的 {@code killPlayer}（只对疯魔目标或不在禁锢中的小丑到达，且在 NoellesRoles 亲手
 * 削去一层疯魔护甲之后）经 {@code Attacks.strike} 出手（2026-12-03，模式互通），作为在射手视线击中的部位上造成
 * {@link DemonHunterPistolRules#SHOT_DAMAGE} 的一枪，并以那次调用本身（连同参数）作为其击杀（{@code item.gun.GunBodyShot}）：血量池
 * 覆盖目标时落在血量池上，其余情况以及经由替身命中的目标则就是该击杀本身。随后血量池的疯魔护甲护盾像击杀时那样吃掉第二层，因此
 * 一枪仍让疯魔目标失去两层。接收器的其余部分保持不变：HEAD 守卫、目标查找、同一调用处的返还子弹 {@code @Inject}（在这一击之前
 * 执行）、其后 NoellesRoles 的小丑返还、冷却。类级 {@code remap = false}（只涉及 Wathe / NoellesRoles 成员）。
 */
@Mixin(value = DemonHunterShootC2SPacket.Receiver.class, remap = false)
public abstract class DemonHunterPistolBodyHitMixin {
    @WrapOperation(method = "receive(Lorg/agmas/noellesroles/demonhunter/DemonHunterShootC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/game/GameFunctions;killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;)V"),
            require = 1, allow = 1)
    private void sparkdlc$shotOnThePool(ServerPlayerEntity target, boolean spawnBody, ServerPlayerEntity shooter,
                                        Identifier deathReason, Operation<Void> original,
                                        DemonHunterShootC2SPacket payload, ServerPlayNetworking.Context context) {
        Attacks.strike(GunBodyShot.onLook(shooter, target, deathReason, DemonHunterPistolRules.SHOT_DAMAGE, true)
                        .outright(GunBodyShot.isStandIn(shooter, payload.target(), target))
                        .build(),
                () -> original.call(target, spawnBody, shooter, deathReason));
    }
}
