package dev.caecorthus.sparkdlc.mixin.role.killer.bellringer;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeService;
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
 * {@code TaskComplete.EVENT}, and scale drain while an Echo task is active. The first two also carry 夏目安安's
 * purple-task rules (one wrap per call site, since {@code allow = 1}); her decisions live in {@link NatsumeTasks} and
 * {@link NatsumeService}, and this class only asks them. Never {@code @Redirect}
 * (the traits already redirect call sites here); coexists with the Wraith HEAD cancel. Every target
 * descriptor uses only Wathe/Fabric/JDK types, so {@code remap = false} holds in dev and production.
 * Pinned Wathe 1.5.6 bytecode: serverTick has exactly one {@code generateTask()} call, one
 * {@code Event.invoker()} call (TaskComplete) with a single TrainTask local in scope, and one GETSTATIC
 * {@code MOOD_DRAIN}; clientTick has one GETSTATIC {@code MOOD_DRAIN}.
 * Wathe 情绪循环中的钟声回响接口：暂停常规任务生成、使回响任务完成不触发 {@code TaskComplete.EVENT}、
 * 并在回响任务期间放大消耗。前两处同时承载夏目安安的紫色任务规则（{@code allow = 1}，每个调用点只有一个包装）；
 * 判定在 {@link NatsumeTasks} 与 {@link NatsumeService} 中，本类只负责询问。禁止使用 {@code @Redirect}（天赋已重定向此处调用点）；与冤魂的 HEAD 取消共存。
 * 所有目标描述符仅含 Wathe/Fabric/JDK 类型，因此 {@code remap = false} 在开发与生产环境均成立。
 * 锁定 Wathe 1.5.6 字节码：serverTick 恰有一次 {@code generateTask()} 调用、一次 {@code Event.invoker()}
 * 调用（TaskComplete，作用域内仅一个 TrainTask 局部变量）和一次 GETSTATIC {@code MOOD_DRAIN}；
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
        if (BellRingerEchoRuntime.holdsNormalTasks(player) || NatsumeTasks.hasPurpleTask(player)) return null;
        if (player instanceof ServerPlayerEntity server && NatsumeService.isNatsume(server)) {
            NatsumeTasks.generateSpecialTask(server);
            return null;
        }
        return original.call(instance);
    }

    /**
     * Server authority: the Echo task, and 夏目安安's purple task (checked first, which also clears it:
     * {@link NatsumeService#consumePurpleCompletion}), keep Wathe's +0.5 mood and TaskCompletePayload (both run
     * before this call) but swap the TaskComplete invoker for a no-op, so no mod's listener pays or counts them.
     * 服务端权威：回响任务与夏目安安的紫色任务（先检查，同时将其清除：{@link NatsumeService#consumePurpleCompletion}）
     * 保留 Wathe 的 +0.5 理智与 TaskCompletePayload（二者都在此调用之前执行），但将 TaskComplete 调用器替换为空实现，
     * 使任何模组的监听器都不会为其发放奖励或计数。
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
        return NatsumeService.consumePurpleCompletion(player, task)
                || BellRingerEchoRuntime.consumeEchoCompletion(player, task)
                ? BellRingerEchoRuntime.SUPPRESSED_TASK_COMPLETE
                : invoker;
    }

    /**
     * Both sides: multiplies the per-task drain constant, so it composes multiplicatively with the
     * traits' and the Professor sedative's {@code setMood} argument modifiers instead of replacing them.
     * The client reads the owner-synced Echo marker for its local drain prediction.
     * 双端：放大单任务消耗常量，从而与天赋、教授镇静剂对 {@code setMood} 参数的修改相乘叠加而非覆盖。
     * 客户端依据仅同步给拥有者的回响标记进行本地消耗预测。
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
        return BellRingerEchoRuntime.scaleDrain(player, drain);
    }
}
