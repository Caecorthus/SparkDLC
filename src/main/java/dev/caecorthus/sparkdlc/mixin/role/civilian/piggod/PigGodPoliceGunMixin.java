package dev.caecorthus.sparkdlc.mixin.role.civilian.piggod;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.GunShootPayload;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Join the other police wraps on Wathe's post-shot Vigilante checks (mood and cooldown only). This does not
 * decide who can fire or change the innocent-shot punishment.
 * 与其他警职一样，仅在 Wathe 射击后的理智和冷却判定中享受义警待遇。不限制开枪者，也不改变误杀惩罚。
 */
@Mixin(value = GunShootPayload.Receiver.class, remap = false)
public abstract class PigGodPoliceGunMixin {
    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;"
            + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/GameWorldComponent;isRole("
                    + "Lnet/minecraft/entity/player/PlayerEntity;Ldev/doctor4t/wathe/api/Role;)Z"))
    private boolean sparkdlc$pigGodPoliceExemptions(GameWorldComponent game, PlayerEntity player,
                                                    Role queriedRole, Operation<Boolean> original) {
        return original.call(game, player, queriedRole)
                || (queriedRole == WatheRoles.VIGILANTE && PigGodRules.isPigGod(game.getRole(player)));
    }
}
