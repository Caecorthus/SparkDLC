package dev.caecorthus.sparkdlc.mixin.moodtask;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTaskKind;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Appends the eight StarRailExpress mood tasks ({@link ExtraMoodTaskKind}) to Wathe's {@code PlayerMoodComponent.Task}.
 * Wathe's {@code <clinit>} ends with {@code $VALUES = $values()}; at TAIL the four built-ins are set, and replacing
 * {@code $VALUES} there means every later {@code values()}, {@code valueOf}, {@code EnumMap} and switch map already
 * sees the extended set. The ordinals are fixed (the kinds' order after Wathe's four) on both sides, which the
 * ordinal-based task sync needs. The handler must not call {@code valueOf}, an {@code EnumMap}/{@code EnumSet} or
 * anything that caches the class before the write.
 * 把八种残月理智任务（{@link ExtraMoodTaskKind}）追加到 Wathe 的 {@code PlayerMoodComponent.Task}。Wathe 的 {@code <clinit>} 以
 * {@code $VALUES = $values()} 结尾；在 TAIL 时四个内置常量已就绪，此时替换 {@code $VALUES}，之后所有 {@code values()}、
 * {@code valueOf}、{@code EnumMap} 与 switch 映射看到的都是扩展后的集合。序号在两端固定（Wathe 四种之后按种类顺序），
 * 这是按序号同步任务所必需的。处理器不得调用 {@code valueOf}、{@code EnumMap}/{@code EnumSet} 或任何会在写入前缓存该类的东西。
 */
@Mixin(value = PlayerMoodComponent.Task.class, remap = false)
public abstract class MoodTaskEnumExtensionMixin {
    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void sparkdlc$appendExtraMoodTasks(CallbackInfo ci) {
        PlayerMoodComponent.Task[] original = PlayerMoodComponent.Task.values();
        ExtraMoodTaskKind[] kinds = ExtraMoodTaskKind.values();
        PlayerMoodComponent.Task[] created = new PlayerMoodComponent.Task[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            created[i] = MoodTaskEnumAccessor.sparkdlc$newConstant(kinds[i].constantName(), original.length + i,
                    ExtraMoodTasks.setFunction(kinds[i]));
        }
        MoodTaskEnumAccessor.sparkdlc$setValues(ExtraMoodTasks.install(original, created));
    }
}
