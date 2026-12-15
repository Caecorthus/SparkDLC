package dev.caecorthus.sparkdlc.mixin.moodtask;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskRewards;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import java.util.Map;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Wathe's two task factories only know its own four tasks: {@code generateTask} and {@code createDummyTask} switch on
 * the ordinal and throw for any other. This keeps the appended StarRailExpress tasks out of Wathe's own draw, widens
 * the finished draw to the appended tasks the map enables ({@link ExtraMoodTasks#widenDraw}, same odds for every
 * candidate), and builds the client's placeholder of an appended task. The draw is widened at RETURN, so a HEAD cancel
 * (Minimalism's cap) or a held generation (the Bell Ringer Echo, 夏目安安) hands out nothing, appended tasks included.
 * Wathe 的两个任务工厂只认识它自己的四种任务：{@code generateTask} 与 {@code createDummyTask} 按序号 switch，遇到其他序号就抛出。
 * 本类把追加的残月任务排除在 Wathe 自己的抽签之外，在抽签结束时把它扩展到地图启用的追加任务（{@link ExtraMoodTasks#widenDraw}，
 * 每个候选概率不变），并为客户端构造追加任务的占位任务。扩展发生在 RETURN，因此 HEAD 取消（极简主义的上限）或被暂停的生成
 * （敲钟人回响、夏目安安）都不会发放任何任务，追加任务也不例外。
 */
@Mixin(value = PlayerMoodComponent.class, remap = false)
public abstract class ExtraMoodTaskGenerationMixin {
    @Shadow @Final private PlayerEntity player;
    @Shadow @Final public Map<PlayerMoodComponent.Task, PlayerMoodComponent.TrainTask> tasks;
    @Shadow @Final public Map<PlayerMoodComponent.Task, Integer> timesGotten;

    @ModifyExpressionValue(method = "generateTask", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent$Task;values()[Ldev/doctor4t/wathe/cca/PlayerMoodComponent$Task;"))
    private PlayerMoodComponent.Task[] sparkdlc$keepExtrasOutOfWatheDraw(PlayerMoodComponent.Task[] original) {
        return ExtraMoodTasks.withoutExtras(original);
    }

    @Inject(method = "generateTask", at = @At("RETURN"), cancellable = true)
    private void sparkdlc$widenDrawToExtras(CallbackInfoReturnable<PlayerMoodComponent.TrainTask> cir) {
        if (player instanceof ServerPlayerEntity server) {
            cir.setReturnValue(ExtraMoodTasks.widenDraw(server, tasks, timesGotten,
                    task -> MapTaskRewards.nativeEnabled(server, task) && ExtraMoodTasks.performable(server, task),
                    cir.getReturnValue()));
        }
    }

    @Inject(method = "createDummyTask", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$dummyExtraTask(PlayerMoodComponent.Task task,
                                         CallbackInfoReturnable<PlayerMoodComponent.TrainTask> cir) {
        PlayerMoodComponent.TrainTask extra = ExtraMoodTasks.create(task);
        if (extra != null) {
            cir.setReturnValue(extra);
        }
    }
}
