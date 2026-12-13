package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.role.civilian.saint.SaintGunShotService;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveConsequenceService;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Set;

/**
 * Prevents Impostors from being treated as innocent Jester triggers, and keeps the Saint's gunshot, which never kills,
 * from starting a real Jester's fake death (owner 2026-12-12; the hidden trait's own trigger skips it in
 * {@code JesterTraitService}).
 * 防止内鬼在击杀小丑时被 NoellesRoles 当作触发小丑时刻的好人；圣徒永不致死的枪击也不会让真正的小丑进入假死（所有者
 * 2026-12-12；隐藏词条自己的触发在 {@code JesterTraitService} 中跳过它）。
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class NoellesRolesJesterMomentMixin {
    @Redirect(
            method = "lambda$registerEvents$5",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/api/Role;isInnocent()Z"
            )
    )
    private static boolean sparkdlc$impostorDoesNotTriggerJesterMoment(
            Role killerRole,
            ServerPlayerEntity victim,
            ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        if (SaintGunShotService.isNonLethalShot(victim, killer, deathReason)) {
            return false;
        }
        return EffectiveConsequenceService.shouldTriggerJesterMoment(
                killerRole,
                killer == null ? Set.of() : TraitPlayerComponent.KEY.get(killer).getActiveTraitIds()
        );
    }
}
