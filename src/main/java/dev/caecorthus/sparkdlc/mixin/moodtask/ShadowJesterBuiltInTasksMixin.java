package dev.caecorthus.sparkdlc.mixin.moodtask;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import org.agmas.noellesroles.shadowjester.ShadowJesterPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * NoellesRoles' Shadow Jester deals initial tasks drawn from {@code Task.values()} and builds them with a switch over
 * Wathe's four tasks that throws for any other ordinal; it keeps dealing Wathe's own four only.
 * NoellesRoles 的影小丑从 {@code Task.values()} 中抽取初始任务，并用只覆盖 Wathe 四种任务、遇到其他序号就抛出的 switch 构造；
 * 它仍只发放 Wathe 自己的四种。
 */
@Mixin(value = ShadowJesterPlayerComponent.class, remap = false)
public abstract class ShadowJesterBuiltInTasksMixin {
    @ModifyExpressionValue(method = "injectInitialTasks", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent$Task;values()[Ldev/doctor4t/wathe/cca/PlayerMoodComponent$Task;"))
    private static PlayerMoodComponent.Task[] sparkdlc$builtInTasksOnly(PlayerMoodComponent.Task[] original) {
        return ExtraMoodTasks.withoutExtras(original);
    }
}
