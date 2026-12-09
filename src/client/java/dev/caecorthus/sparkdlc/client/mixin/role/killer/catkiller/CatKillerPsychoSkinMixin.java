package dev.caecorthus.sparkdlc.client.mixin.role.killer.catkiller;

import dev.caecorthus.sparkdlc.client.role.killer.catkiller.CatKillerPsychoSkin;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives a Cat Killer in Wathe's psycho mode its own psycho skin in place of Wathe's ({@link CatKillerPsychoSkin}).
 * 让处于 Wathe 狂暴中的猫娘杀手显示自己的狂暴皮肤，取代 Wathe 的狂暴皮肤（{@link CatKillerPsychoSkin}）。
 *
 * <p>Wathe sets its psycho skin with a cancelling HEAD inject on getTexture (priority 1000), and that early return
 * skips every RETURN hook, so this is a cancelling HEAD inject too (the Depression trait's precedent). HEAD callbacks
 * run in ascending priority: 450 answers before the Depression trait's grey skin (500) and Wathe, so a role's own skin
 * wins over a trait's. It answers exactly where Wathe's psycho skin would, so every rule that Wathe's psycho skin
 * already overrides or skips is unchanged. The first-person arm is {@link CatKillerPsychoArmSkinMixin}.
 * <p>Wathe 用 getTexture 上可取消的 HEAD 注入（优先级 1000）设置狂暴皮肤，这次提前返回会跳过所有 RETURN 钩子，因此这里同样是
 * 可取消的 HEAD 注入（抑郁词条先例）。HEAD 回调按优先级从低到高执行：450 先于抑郁词条的灰度皮肤（500）与 Wathe 作答，因此职业
 * 自己的皮肤优先于词条的。它只在 Wathe 本会画狂暴皮肤的地方作答，因此 Wathe 狂暴皮肤原本覆盖或跳过的规则都不变。第一人称手臂见
 * {@link CatKillerPsychoArmSkinMixin}。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 450)
public abstract class CatKillerPsychoSkinMixin {
    @Inject(
            method = "getTexture(Lnet/minecraft/client/network/AbstractClientPlayerEntity;)Lnet/minecraft/util/Identifier;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$catKillerPsychoTexture(
            AbstractClientPlayerEntity player,
            CallbackInfoReturnable<Identifier> cir
    ) {
        Identifier texture = CatKillerPsychoSkin.textureFor(player);
        if (texture != null) {
            cir.setReturnValue(texture);
        }
    }
}
