package dev.caecorthus.sparkdlc.mixin.role.killer.bellringer;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumePurpleTasks;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeService;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeTaskMarks;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeTasks;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bell Echo seams inside Wathe's mood loop: hold normal task generation, keep the Echo completion out of
 * {@code TaskComplete.EVENT}, and scale drain while an Echo task is active. They also carry 夏目安安's purple-task
 * rules and her special-task hand-out (one wrap per call site, since {@code allow = 1}), with the Echo first wherever
 * both could answer (the Echo wins: a player never holds both); her decisions live in {@link NatsumePurpleTasks},
 * {@link NatsumeTasks} and {@link NatsumeService}, and this class only asks them. The halved purple-task sanity
 * reward is here too, next to the completion it belongs to. Never {@code @Redirect}
 * (the traits already redirect call sites here); coexists with the Wraith HEAD cancel. Every target
 * descriptor uses only Wathe/Fabric/JDK types or a constant, so {@code remap = false} holds in dev and production.
 * Pinned Wathe 1.5.6 bytecode: serverTick has exactly one {@code generateTask()} call, one
 * {@code Event.invoker()} call (TaskComplete) with a single TrainTask local in scope, one GETSTATIC
 * {@code MOOD_DRAIN} and one {@code 0.5F} constant (the completion {@code setMood(mood + 0.5F)}, with the same single
 * TrainTask local in scope; Noa's lock wraps the same constant); clientTick has one GETSTATIC {@code MOOD_DRAIN}.
 * Wathe 情绪循环中的钟声回响接口：暂停常规任务生成、使回响任务完成不触发 {@code TaskComplete.EVENT}、
 * 并在回响任务期间放大消耗。这些接口同时承载夏目安安的紫色任务规则与她的特殊任务发放（{@code allow = 1}，每个调用点
 * 只有一个包装），两者都可能作答时回响优先（回响获胜：玩家绝不会同时持有两者）；判定在 {@link NatsumePurpleTasks}、
 * {@link NatsumeTasks} 与 {@link NatsumeService} 中，本类只负责询问。紫色任务减半的理智奖励也在这里，紧邻其所属的完成结算。
 * 禁止使用 {@code @Redirect}（天赋已重定向此处调用点）；与冤魂的 HEAD 取消共存。
 * 所有目标描述符仅含 Wathe/Fabric/JDK 类型或常量，因此 {@code remap = false} 在开发与生产环境均成立。
 * 锁定 Wathe 1.5.6 字节码：serverTick 恰有一次 {@code generateTask()} 调用、一次 {@code Event.invoker()}
 * 调用（TaskComplete，作用域内仅一个 TrainTask 局部变量）、一次 GETSTATIC {@code MOOD_DRAIN} 和一个 {@code 0.5F} 常量
 * （完成任务的 {@code setMood(mood + 0.5F)}，作用域内同样仅一个 TrainTask 局部变量；诺亚的锁定也包装此常量）；
 * clientTick 恰有一次 GETSTATIC {@code MOOD_DRAIN}。
 */
@Mixin(value = PlayerMoodComponent.class, remap = false)
public abstract class PlayerMoodComponentBellEchoMixin {
    @Shadow
    @Final
    private PlayerEntity player;

    /**
     * Echo and purple tasks pause ordinary generation. Natsume gets one special task on the native timer.
     * 回响和紫色任务期间暂停常规任务；夏目安安沿用原生计时，每次刷新发放一项特殊任务。
     */
    @WrapOperation(
            method = "serverTick",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent;generateTask()Ldev/doctor4t/wathe/cca/PlayerMoodComponent$TrainTask;"
            ),
            require = 1,
            allow = 1
    )
    private PlayerMoodComponent.TrainTask sparkdlc$holdTasksDuringBellEcho(
            PlayerMoodComponent instance,
            Operation<PlayerMoodComponent.TrainTask> original
    ) {
        if (BellRingerEchoRuntime.holdsNormalTasks(player) || NatsumePurpleTasks.hasPurple(player)) return null;
        if (player instanceof ServerPlayerEntity server && NatsumeService.isNatsume(server)) {
            NatsumeTasks.generateSpecialTask(server);
            return null;
        }
        return original.call(instance);
    }

    /**
     * Server authority: the Echo task (checked first), and otherwise 夏目安安's purple task (which also clears its bit:
     * {@link NatsumePurpleTasks#consumeCompletion}), keep Wathe's mood gain (halved for a purple task, below) and
     * TaskCompletePayload (both run before this call) but swap the TaskComplete invoker for a no-op, so no mod's
     * listener pays or counts them. Either still ends 夏目安安's task marks on the player
     * ({@link NatsumeTaskMarks#onTaskCompleted}).
     * 服务端权威：回响任务（先检查），否则为夏目安安的紫色任务（同时清除其位：{@link NatsumePurpleTasks#consumeCompletion}），
     * 保留 Wathe 的理智回复（紫色任务减半，见下）与 TaskCompletePayload（二者都在此调用之前执行），但将 TaskComplete
     * 调用器替换为空实现，使任何模组的监听器都不会为其发放奖励或计数。两者仍会结束该玩家身上夏目安安的任务标记
     * （{@link NatsumeTaskMarks#onTaskCompleted}）。
     */
    @ModifyExpressionValue(
            method = "serverTick",
            at = @At(value = "INVOKE", target = "Lnet/fabricmc/fabric/api/event/Event;invoker()Ljava/lang/Object;"),
            require = 1,
            allow = 1
    )
    private Object sparkdlc$suppressBellEchoTaskComplete(
            Object invoker,
            @Local PlayerMoodComponent.TrainTask task
    ) {
        if (!BellRingerEchoRuntime.consumeEchoCompletion(player, task)
                && !NatsumePurpleTasks.consumeCompletion(player, task)) {
            return invoker;
        }
        // Still a completed task for 夏目安安's task marks, though no TaskComplete fires.
        // 虽不触发 TaskComplete，对夏目安安的任务标记仍算完成了一项任务。
        if (player instanceof ServerPlayerEntity server) {
            NatsumeTaskMarks.onTaskCompleted(server);
        }
        return BellRingerEchoRuntime.SUPPRESSED_TASK_COMPLETE;
    }

    /**
     * Server authority: a completed purple task restores only {@code NatsumeRules.PURPLE_SANITY_REWARD} of Wathe's
     * +0.5 ({@link NatsumePurpleTasks#completionReward}, a non-consuming check: the bit is cleared by the TaskComplete
     * wrap above, which runs later in the same iteration). A {@code min}, so it chains with Noa's lock in either order.
     * 服务端权威：完成的紫色任务只回复 Wathe +0.5 中的 {@code NatsumeRules.PURPLE_SANITY_REWARD}
     * （{@link NatsumePurpleTasks#completionReward}，只检查不消耗：该位由上方的 TaskComplete 包装在同一轮循环中稍后清除）。
     * 取 {@code min}，因此与诺亚的锁定以任意顺序串联。
     */
    @ModifyExpressionValue(
            method = "serverTick",
            at = @At(value = "CONSTANT", args = "floatValue=0.5"),
            require = 1,
            allow = 1
    )
    private float sparkdlc$halvePurpleTaskReward(float reward, @Local PlayerMoodComponent.TrainTask task) {
        return NatsumePurpleTasks.completionReward(player, task, reward);
    }

    /**
     * Both sides: multiplies the per-task drain constant, so it composes multiplicatively with the
     * traits' and the Professor sedative's {@code setMood} argument modifiers instead of replacing them.
     * The Echo scale wins; otherwise a purple holder drains {@code NatsumeRules.PURPLE_DRAIN_MULTIPLIER} times.
     * The client reads the owner-synced Echo marker and purple mask for its local drain prediction.
     * 双端：放大单任务消耗常量，从而与天赋、教授镇静剂对 {@code setMood} 参数的修改相乘叠加而非覆盖。
     * 回响的倍率优先；否则持有紫色任务的玩家按 {@code NatsumeRules.PURPLE_DRAIN_MULTIPLIER} 倍消耗。
     * 客户端依据仅同步给拥有者的回响标记与紫色掩码进行本地消耗预测。
     */
    @ModifyExpressionValue(
            method = {"serverTick", "clientTick"},
            at = @At(
                    value = "FIELD",
                    target = "Ldev/doctor4t/wathe/game/GameConstants;MOOD_DRAIN:F",
                    opcode = Opcodes.GETSTATIC
            ),
            require = 2,
            allow = 2
    )
    private float sparkdlc$scaleBellEchoDrain(float drain) {
        return BellRingerEchoRuntime.holdsNormalTasks(player)
                ? BellRingerEchoRuntime.scaleDrain(player, drain)
                : NatsumePurpleTasks.scaleDrain(player, drain);
    }
}
