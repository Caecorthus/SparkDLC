package dev.caecorthus.sparkdlc.client.mixin.hud;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.client.hud.topleft.TaskListTail;
import dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeTaskRows;
import dev.caecorthus.sparkdlc.client.role.witch.abysslistener.AbyssZoneExposureTaskLine;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.client.gui.MoodRenderer;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client presentation seam for the display-only lines appended under Wathe's top-left task list
 * ({@link TaskListTail}): the Abyss Listener's pseudo task 「快离开这里！！！」 ({@link AbyssZoneExposureTaskLine}), then
 * 夏目安安's special tasks ({@link NatsumeTaskRows}, owner 2026-12-05: in the task list like Wathe's own tasks). Pinned
 * Wathe 1.5.6 {@code renderHud}: the only {@code Map.isEmpty()} is the {@code renderers.isEmpty()} mood-bar alpha
 * gate, and {@code moodTextWidth} is written once per branch right before the mood icon/bar are drawn (after the
 * psycho early return and after every task row was drawn). Name-only selector and JDK/Wathe-only targets, so
 * {@code remap = false}; no {@code @Redirect}, so it coexists with the trait and Wraith redirects in the same method.
 * Never touches Wathe's task map.
 * 追加在 Wathe 左上角任务列表下方的仅显示行的客户端表现接缝（{@link TaskListTail}）：深渊聆听者的临时任务「快离开这里！！！」
 * （{@link AbyssZoneExposureTaskLine}），然后是夏目安安的特殊任务（{@link NatsumeTaskRows}，所有者 2026-12-05：与 Wathe 自己的
 * 任务一样放在任务列表中）。锁定 Wathe 1.5.6 {@code renderHud}：唯一的 {@code Map.isEmpty()} 是理智条透明度判断
 * {@code renderers.isEmpty()}，{@code moodTextWidth} 在两个分支中各写入一次，紧接着绘制理智图标与理智条（位于疯魔提前返回与
 * 所有任务行绘制之后）。仅按名称选择方法且目标只含 JDK/Wathe 类型，因此 {@code remap = false}；不使用 {@code @Redirect}，
 * 可与同一方法中词条与冤魂的重定向共存。从不触碰 Wathe 任务表。
 */
@Mixin(value = MoodRenderer.class, remap = false)
public abstract class MoodRendererTaskTailMixin {
    @Shadow
    @Final
    private static Map<PlayerMoodComponent.Task, ?> renderers;

    /** An appended line keeps the mood bar visible like a task row. / 追加行与任务行一样让理智条保持可见。 */
    @ModifyExpressionValue(
            method = "renderHud",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;isEmpty()Z", ordinal = 0),
            require = 1,
            allow = 1
    )
    private static boolean sparkdlc$appendedLinesKeepMoodBar(boolean noTaskRows) {
        PlayerEntity player = MinecraftClient.getInstance().player;
        return noTaskRows
                && !AbyssZoneExposureTaskLine.occupiesRow(player)
                && !NatsumeTaskRows.occupiesRow(player)
                && !dev.caecorthus.sparkdlc.client.compat.mapcontent.MapTaskHud.occupiesRow(player);
    }

    /**
     * Draws the appended lines below the last row, then re-targets the mood bar at the real bottom.
     * 在最后一行下方绘制追加行，再让理智条以真正的底部为准。
     */
    @Inject(
            method = "renderHud",
            at = @At(
                    value = "FIELD",
                    target = "Ldev/doctor4t/wathe/client/gui/MoodRenderer;moodTextWidth:F",
                    opcode = Opcodes.PUTSTATIC,
                    shift = At.Shift.AFTER
            ),
            require = 2,
            allow = 2
    )
    private static void sparkdlc$renderAppendedTaskLines(
            PlayerEntity player,
            TextRenderer textRenderer,
            DrawContext context,
            RenderTickCounter tickCounter,
            CallbackInfo ci
    ) {
        float delta = tickCounter.getTickDelta(true);
        TaskListTail watheTail = TaskListTail.ofWatheRows(renderers.values());
        TaskListTail tail = AbyssZoneExposureTaskLine.renderAfterLayout(player, textRenderer, context, delta, watheTail);
        tail = NatsumeTaskRows.renderAfterLayout(player, textRenderer, context, delta, tail);
        tail = dev.caecorthus.sparkdlc.client.compat.mapcontent.MapTaskHud.renderAfterLayout(player, textRenderer, context, delta, tail);
        tail.retargetMood(watheTail, delta, textRenderer);
    }
}
