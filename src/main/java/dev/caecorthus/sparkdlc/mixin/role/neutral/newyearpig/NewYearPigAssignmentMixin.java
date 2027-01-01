package dev.caecorthus.sparkdlc.mixin.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.role.neutral.newyearpig.NewYearPigPlayer;
import dev.caecorthus.sparkdlc.role.neutral.newyearpig.NewYearPigRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * Direct role writes bypass the draw. Guard both inside the replay wrapper, but let clients restore Wathe's UUID list.
 * 直接写入身份会绕过抽取。在回放包裹内拦截两种写入，客户端仍按 Wathe 的 UUID 列表同步。
 */
@Mixin(value = GameWorldComponent.class, remap = false)
public abstract class NewYearPigAssignmentMixin {
    @Shadow @Final private World world;

    @Inject(method = "addRole(Lnet/minecraft/entity/player/PlayerEntity;Ldev/doctor4t/wathe/api/Role;)V",
            at = @At("HEAD"), cancellable = true)
    private void sparkdlc$reservePigForNpc(PlayerEntity player, Role role, CallbackInfo ci) {
        if (world instanceof ServerWorld && NewYearPigRules.isNewYearPig(role) && !(player instanceof NewYearPigPlayer)) {
            ci.cancel();
        }
    }

    @Inject(method = "addRole(Ljava/util/UUID;Ldev/doctor4t/wathe/api/Role;)V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$reservePigForNpcUuid(UUID player, Role role, CallbackInfo ci) {
        if (world instanceof ServerWorld && NewYearPigRules.isNewYearPig(role)
                && !(world.getPlayerByUuid(player) instanceof NewYearPigPlayer)) {
            ci.cancel();
        }
    }
}
