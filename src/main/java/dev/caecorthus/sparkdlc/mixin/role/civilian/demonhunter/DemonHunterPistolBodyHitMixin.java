package dev.caecorthus.sparkdlc.mixin.role.civilian.demonhunter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterPistolRules;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.demonhunter.DemonHunterShootC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * NoellesRoles' Demon Hunter pistol on the body-health pool: its one {@code killPlayer} (reached only for a frenzied
 * target or a Jester out of stasis, after NoellesRoles' own strip of one psycho layer) becomes, where the pool covers
 * the target, a hit of {@link DemonHunterPistolRules#SHOT_DAMAGE} on the part the shooter's look strikes, with that
 * very call, arguments and all, as the hit's kill ({@code item.gun.GunBodyShot}). The pool's psycho armour shield
 * then takes the second layer as the kill did, so one shot still costs a frenzied target two layers. Everything else
 * of the receiver is as before: the HEAD guards, the target lookups, the bullet refund {@code @Inject} at this same
 * call (it runs before the hit), NoellesRoles' Jester refund after it, the cooldown. Where the pool does not cover
 * the target the call runs unchanged. Class-level {@code remap = false} (Wathe / NoellesRoles members only).
 * 部位血量池上的 NoellesRoles 猎魔枪：它唯一的 {@code killPlayer}（只对疯魔目标或不在禁锢中的小丑到达，且在 NoellesRoles 亲手
 * 削去一层疯魔护甲之后）在血量池覆盖目标时，变为在射手视线击中的部位上造成 {@link DemonHunterPistolRules#SHOT_DAMAGE} 的一击，并以
 * 那次调用本身（连同参数）作为这一击的击杀（{@code item.gun.GunBodyShot}）。随后血量池的疯魔护甲护盾像击杀时那样吃掉第二层，因此
 * 一枪仍让疯魔目标失去两层。接收器的其余部分保持不变：HEAD 守卫、目标查找、同一调用处的返还子弹 {@code @Inject}（在这一击之前
 * 执行）、其后 NoellesRoles 的小丑返还、冷却。血量池不覆盖目标时该调用原样执行。类级 {@code remap = false}（只涉及 Wathe /
 * NoellesRoles 成员）。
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
        if (!GunBodyShot.poolApplies(target, shooter, deathReason,
                GunBodyShot.isStandIn(shooter, payload.target(), target))) {
            original.call(target, spawnBody, shooter, deathReason);
            return;
        }
        GunBodyShot.land(GunBodyShot.onLook(shooter, target, deathReason, DemonHunterPistolRules.SHOT_DAMAGE, true),
                () -> original.call(target, spawnBody, shooter, deathReason));
    }
}
