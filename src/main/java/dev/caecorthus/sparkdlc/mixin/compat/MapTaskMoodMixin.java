package dev.caecorthus.sparkdlc.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskRewards;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Filters the native pool without changing its enum, weighting or completion event. */
@Mixin(value = PlayerMoodComponent.class, remap = false)
public abstract class MapTaskMoodMixin {
    @Shadow @Final private PlayerEntity player;
    @Shadow @Final public Map<PlayerMoodComponent.Task, PlayerMoodComponent.TrainTask> tasks;

    @ModifyExpressionValue(method = "generateTask", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent$Task;values()[Ldev/doctor4t/wathe/cca/PlayerMoodComponent$Task;"))
    private PlayerMoodComponent.Task[] sparkdlc$enabledNativePool(PlayerMoodComponent.Task[] original) {
        if (!(player instanceof ServerPlayerEntity server)) return original;
        return Arrays.stream(original).filter(type -> MapTaskRewards.nativeEnabled(server, type)).toArray(PlayerMoodComponent.Task[]::new);
    }

    @Inject(method = "serverTick", at = @At("HEAD"))
    private void sparkdlc$removeDisabledNativeTasks(CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity server && tasks.keySet().removeIf(type -> !MapTaskRewards.nativeEnabled(server, type)))
            ((PlayerMoodComponent) (Object) this).sync();
    }

    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent$TrainTask;isFulfilled(Lnet/minecraft/entity/player/PlayerEntity;)Z"))
    private boolean sparkdlc$nativeBaseReward(boolean fulfilled, @Local PlayerMoodComponent.TrainTask task) {
        if (fulfilled && player instanceof ServerPlayerEntity server) MapTaskRewards.nativeCompleted(server, task.getType());
        return fulfilled;
    }

    @ModifyConstant(method = "serverTick", constant = @Constant(floatValue = 0.5F))
    private float sparkdlc$nativeSanityReward(float original, @Local PlayerMoodComponent.TrainTask task) {
        return player instanceof ServerPlayerEntity server ? MapTaskRewards.nativeSanity(server, task.getType(), original) : original;
    }
}
