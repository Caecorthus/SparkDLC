package dev.caecorthus.sparkdlc.mixin.moodtask;

import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import java.util.function.Function;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes Wathe {@code PlayerMoodComponent.Task}'s synthetic {@code $VALUES} array and its private
 * {@code (String name, int ordinal, Function setFunction)} enum constructor to {@link MoodTaskEnumExtensionMixin}.
 * {@code @Mutable} drops ACC_FINAL so the setter may write it. Only the extension mixin may call these, and only from
 * {@code Task.<clinit>}.
 * 向 {@link MoodTaskEnumExtensionMixin} 暴露 Wathe {@code PlayerMoodComponent.Task} 的合成字段 {@code $VALUES} 与私有枚举构造器
 * {@code (String name, int ordinal, Function setFunction)}。{@code @Mutable} 去掉 ACC_FINAL 以允许写入。只能由扩展 mixin 在
 * {@code Task.<clinit>} 中调用。
 */
@Mixin(value = PlayerMoodComponent.Task.class, remap = false)
public interface MoodTaskEnumAccessor {
    @Accessor("$VALUES")
    @Mutable
    static void sparkdlc$setValues(PlayerMoodComponent.Task[] values) {
        throw new AssertionError("mixin accessor");
    }

    @Invoker("<init>")
    static PlayerMoodComponent.Task sparkdlc$newConstant(String name, int ordinal,
                                                         Function<NbtCompound, PlayerMoodComponent.TrainTask> setFunction) {
        throw new AssertionError("mixin invoker");
    }
}
