package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentClient;
import dev.doctor4t.wathe.client.particle.SnowflakeParticle;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The environment's per-flake adjustments, independent of the sabotage adapter. The map's wind pushes
 * the vertical and depth components here — Wathe recomputes both from their sway every tick, so the
 * wind is added after them as a steady offset; the horizontal drift is the one component Wathe keeps
 * from the constructor, which the spawner already carries the wind in. And a snowflake that outlives
 * its snow — the mode switching off, the world losing its environment — dies at once instead of
 * hanging in the air. Without an environment the wind is 0 and nothing dies, so legacy snowflakes are
 * untouched. / 环境的逐雪花调整，独立于破坏适配。地图的风在这里推动垂直与纵深分量——Wathe 每 tick 从
 * 摇摆重算两者，因此风在其后作为恒定偏移加上；水平漂移是 Wathe 从构造器保留的唯一分量，生成器已把
 * 风带入其中。而那些活得比雪更久的雪花——模式关闭、世界失去环境——立即死亡而不是悬在空中。没有环境
 * 时风为 0 且无死亡，旧雪花不受影响。
 */
@Mixin(value = SnowflakeParticle.class, remap = false)
public abstract class MapEnvironmentSnowflakeMixin extends SpriteBillboardParticle {
    protected MapEnvironmentSnowflakeMixin(ClientWorld world, double x, double y, double z) {
        super(world, x, y, z);
    }

    // The class stays remap=false for the wathe-owned target, but `tick` is an inherited Minecraft
    // particle method whose name only exists in named form, so this one injection point must remap.
    // 类级保持 remap=false 以面向 wathe 自有目标，但 `tick` 是继承自 Minecraft 粒子的方法，其名字
    // 只有 named 形态，因此这一个注入点必须重映射。
    @Inject(method = "tick", at = @At("TAIL"), remap = true)
    private void sparkdlc$environmentWind(CallbackInfo ci) {
        if (!MapEnvironmentClient.environmentPresent()) {
            return;
        }
        this.velocityY += MapEnvironmentClient.windY();
        this.velocityZ += MapEnvironmentClient.windZ();
        if (!MapEnvironmentClient.snowfalling()) {
            markDead();
        }
    }
}
