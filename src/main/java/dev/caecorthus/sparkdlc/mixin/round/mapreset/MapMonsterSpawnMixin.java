package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerEntityManager;
import net.minecraft.world.World;
import net.minecraft.world.entity.EntityLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Spawners and saved template mobs can bypass natural spawn checks. Reject them before tracking starts.
 * 刷怪笼和模板自带的怪物可能绕过自然生成检查，在加入地图前统一拦截。 */
@Mixin(ServerEntityManager.class)
public abstract class MapMonsterSpawnMixin {
    @Inject(method = "addEntity(Lnet/minecraft/world/entity/EntityLike;Z)Z", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$keepMapsPeaceful(EntityLike entity, boolean existing, CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof MobEntity mob) || !(mob instanceof HostileEntity || mob.getType().getSpawnGroup() == SpawnGroup.MONSTER)) return;
        var key = mob.getWorld().getRegistryKey();
        if (key != World.OVERWORLD && !NativeSlimeWorld.isRuntimeKey(key) && MapControl.entryOf(key.getValue()) == null) return;
        if (mob.hasVehicle()) mob.stopRiding();
        mob.removeAllPassengers();
        cir.setReturnValue(false);
    }
}
