package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentClient;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The environment profile's answers for the two synced train flags, client worlds only. {@code isFoggy}
 * gates the blizzard fog in vanilla and Sodium; {@code isSnowing} is read by exactly one consumer — the
 * legacy {@code wathe$addSnowflakes} spawn handler — so masking it in a world with an environment is
 * what keeps the legacy source and the environment spawner mutually exclusive, whatever order the two
 * handlers run in. Without an environment snapshot both getters answer exactly what they always did.
 * 环境解析对两个同步列车标记的回答，仅限客户端世界。{@code isFoggy} 是原版与 Sodium 暴风雪雾的闸门；
 * {@code isSnowing} 只有一个消费者——旧的 {@code wathe$addSnowflakes} 生成处理器——因此在有环境的世界里
 * 屏蔽它，就是无论两个处理器以何种顺序执行都能让旧雪源与环境生成器互斥的原因。没有环境快照时，两个
 * getter 的回答与它们一贯的回答完全一致。
 */
@Mixin(value = TrainWorldComponent.class, remap = false, priority = 900)
public abstract class MapEnvironmentTrainStateMixin {
    @Shadow
    @Final
    private World world;

    @ModifyReturnValue(method = "isFoggy", at = @At("RETURN"))
    private boolean sparkdlc$environmentFog(boolean foggy) {
        if (world == null || !world.isClient()) {
            return foggy;
        }
        Boolean override = MapEnvironmentClient.foggyOverride();
        return override == null ? foggy : override;
    }

    /**
     * The presentation clock layered over the sabotage adapter's time. Priority 900 puts this handler
     * behind {@code EngineTrainTimeMixin} in the return chain, so its input is already the engine-adapted
     * time; the environment clock only replaces it when a forced scene actually drives the time, and the
     * engine result passes through bit for bit otherwise — the sabotage semantics never move.
     * 叠在破坏适配时间之上的呈现时钟。优先级 900 使本处理器在返回链中位于 {@code EngineTrainTimeMixin}
     * 之后，因此它的输入已经是动力适配后的时间；环境时钟仅在强制场景真正驱动时间时替换它，其余情况
     * 引擎结果逐位透传——破坏语义绝不动摇。
     */
    @ModifyReturnValue(method = "getTime", at = @At("RETURN"))
    private float sparkdlc$environmentClock(float time) {
        if (world == null || !world.isClient()) {
            return time;
        }
        return MapEnvironmentClient.renderTime(time,
                net.minecraft.client.MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true));
    }

    @ModifyReturnValue(method = "isSnowing", at = @At("RETURN"))
    private boolean sparkdlc$maskLegacySnow(boolean snowing) {
        if (world == null || !world.isClient() || !snowing) {
            return snowing;
        }
        // The environment spawner owns every snowflake of this world, including the inherited blizzard.
        // 这个世界的每一片雪花都归环境生成器所有，包括继承的暴风雪。
        return !MapEnvironmentClient.environmentPresent();
    }
}
