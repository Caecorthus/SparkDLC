package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wathe's train map effects pin the world to their own time of day every tick. In a match copy whose round rules set a
 * time, that time is pinned instead; when the rules let the day cycle, nothing is pinned and the day moves on.
 * Wathe 的列车地图效果每刻把世界钉在自身的时刻。对局规则设置了时刻的比赛副本改为钉在该时刻；规则选择日夜循环时不再钉住，时间照常流逝。
 */
@Mixin(value = TrainWorldComponent.class, remap = false)
public abstract class TrainWorldComponentRoundClockMixin {
    @WrapOperation(method = "serverTick()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/world/ServerWorld;setTimeOfDay(J)V", remap = true))
    private void sparkdlc$roundClock(ServerWorld world, long time, Operation<Void> original) {
        NativeSlimeWorld runtime = NativeSlimeWorld.find(world);
        if (runtime != null) {
            if (runtime.roundTimeFlow() == MapRules.FLOW_CYCLE) return;
            if (runtime.roundTimeOfDay() != MapRules.MAP_TIME) {
                original.call(world, (long) runtime.roundTimeOfDay());
                return;
            }
        }
        original.call(world, time);
    }
}
