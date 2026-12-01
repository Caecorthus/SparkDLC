package dev.caecorthus.sparkdlc.client.mixin.blood;

import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.config.BloodAppearance;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Recolours Wathe Blood particles while they are built. Its sprite is a plain white 16x16 square, so the particle's
 * own tint channels are the entire colour — overriding them yields any hue without shipping a texture.
 * 在 Wathe Blood 粒子构建前重新着色。它的精灵是 16x16 纯白方块，因此粒子自身的着色通道就是全部颜色——覆盖它们即可得到任意
 * 色相，无需附带纹理。
 *
 * <p>{@code @Pseudo} plus a string target date from when Wathe Blood was optional; since 2026-12-01 it is required on
 * the client ({@code client.health.condition.WatheBloodRequirement}), and the bleeding drips use the same particle, so
 * this tint applies to them too.
 * {@code @Pseudo} 加字符串目标来自 Wathe Blood 还是可选依赖的时候；自 2026-12-01 起它在客户端为必需
 * （{@code client.health.condition.WatheBloodRequirement}），流血血滴也使用同一粒子，因此本着色同样作用于它们。</p>
 */
@Pseudo
@Mixin(targets = "wathe_blood.particle.BloodParticle")
public abstract class BloodParticleMixin {
    // The target is a mod class, so its override keeps the intermediary name from the parent it compiles against:
    // Particle#buildGeometry is method_3074 here. A Yarn name would never match at runtime.
    // 目标是模组类，其覆写方法保留着编译时父类的中介名：Particle#buildGeometry 在这里就是 method_3074。用 Yarn 名在运行时
    // 永远匹配不上。
    @Unique
    private boolean sparkdlc$tinted;
    @Unique
    private float sparkdlc$red;
    @Unique
    private float sparkdlc$green;
    @Unique
    private float sparkdlc$blue;

    @Inject(method = "method_3074", at = @At("HEAD"), cancellable = true, require = 0)
    private void sparkdlc$tintBlood(VertexConsumer buffer, Camera camera, float tickDelta, CallbackInfo ci) {
        BloodAppearance appearance = SparkDlcClientSettings.bloodAppearance();
        // Hidden draws nothing at all. Writing alpha 0 into the particle instead would outlive the setting: a stain
        // spawned while hidden would stay invisible after the player picked a colour again.
        // 「隐藏」直接什么都不画。如果改为把 alpha 0 写进粒子，这个值会比设置活得更久：隐藏期间生成的血迹在玩家重新选了颜色
        // 之后仍然看不见。
        if (appearance == BloodAppearance.OFF) {
            ci.cancel();
            return;
        }
        float[] tint = appearance.tint();
        if (tint == null) {
            return;
        }
        // The tint is lent for this one draw and handed back afterwards, so the particle's own colour — and whatever
        // the mod does to it as the stain ages — is still there when the player goes back to the original.
        // 着色只借给这一次绘制，画完即还，因此粒子自身的颜色——以及模组随血迹老化对它做的处理——在玩家换回原色时仍然都在。
        ParticleAccessorMixin accessor = (ParticleAccessorMixin) (Object) this;
        this.sparkdlc$red = accessor.sparkdlc$getRed();
        this.sparkdlc$green = accessor.sparkdlc$getGreen();
        this.sparkdlc$blue = accessor.sparkdlc$getBlue();
        this.sparkdlc$tinted = true;
        accessor.sparkdlc$setRed(tint[0]);
        accessor.sparkdlc$setGreen(tint[1]);
        accessor.sparkdlc$setBlue(tint[2]);
    }

    @Inject(method = "method_3074", at = @At("RETURN"), require = 0)
    private void sparkdlc$restoreBlood(VertexConsumer buffer, Camera camera, float tickDelta, CallbackInfo ci) {
        if (!this.sparkdlc$tinted) {
            return;
        }
        this.sparkdlc$tinted = false;
        ParticleAccessorMixin accessor = (ParticleAccessorMixin) (Object) this;
        accessor.sparkdlc$setRed(this.sparkdlc$red);
        accessor.sparkdlc$setGreen(this.sparkdlc$green);
        accessor.sparkdlc$setBlue(this.sparkdlc$blue);
    }
}
