package dev.caecorthus.sparkdlc.mixin.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * Wathe joins the dead voice group before KillPlayer.AFTER. Record only new deaths, before the group can speak.
 * Wathe 在 KillPlayer.AFTER 之前就让死者加入语音组。只记录新增的死亡，在入组前隔离。
 */
@Mixin(value = GameWorldComponent.class, remap = false)
public abstract class GameWorldComponentLoneWalkerDeathMixin {
    @Shadow @Final private World world;

    @Inject(method = "markPlayerDead(Ljava/util/UUID;)V", at = @At("HEAD"))
    private void sparkdlc$isolateMomentDeath(UUID uuid, CallbackInfo ci) {
        if (!world.isClient && !((GameWorldComponent) (Object) this).isPlayerDead(uuid)) {
            RefugeeComponent.get(world).recordMomentDeath(uuid);
        }
    }
}
