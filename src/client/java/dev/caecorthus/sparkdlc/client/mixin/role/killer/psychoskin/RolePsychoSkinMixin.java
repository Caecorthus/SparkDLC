package dev.caecorthus.sparkdlc.client.mixin.role.killer.psychoskin;

import dev.caecorthus.sparkdlc.client.role.killer.psychoskin.RolePsychoSkin;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives a role with its own psycho skin (the Cat Killer, Remilia: {@link RolePsychoSkin}) that skin in place of Wathe's
 * while the player is in Wathe's psycho mode. It was the Cat Killer's mixin until 2026-12-09 and keeps its place in the
 * client config.
 * 让拥有自己狂暴皮肤的职业（猫娘杀手、蕾米莉亚：{@link RolePsychoSkin}）在 Wathe 狂暴期间显示该皮肤，取代 Wathe 的狂暴皮肤。
 * 2026-12-09 之前它是猫娘杀手的 mixin，在客户端配置中的位置不变。
 *
 * <p>Wathe sets its psycho skin with a cancelling HEAD inject on getTexture (priority 1000), and that early return
 * skips every RETURN hook, so this is a cancelling HEAD inject too (the Depression trait's precedent). HEAD callbacks
 * run in ascending priority: 450 answers before the Depression trait's grey skin (500) and Wathe, so a role's own skin
 * wins over a trait's. It answers exactly where Wathe's psycho skin would, so every rule that Wathe's psycho skin
 * already overrides or skips is unchanged. The first-person arm is {@link RolePsychoArmSkinMixin}.
 * <p>Wathe 用 getTexture 上可取消的 HEAD 注入（优先级 1000）设置狂暴皮肤，这次提前返回会跳过所有 RETURN 钩子，因此这里同样是
 * 可取消的 HEAD 注入（抑郁词条先例）。HEAD 回调按优先级从低到高执行：450 先于抑郁词条的灰度皮肤（500）与 Wathe 作答，因此职业
 * 自己的皮肤优先于词条的。它只在 Wathe 本会画狂暴皮肤的地方作答，因此 Wathe 狂暴皮肤原本覆盖或跳过的规则都不变。第一人称手臂见
 * {@link RolePsychoArmSkinMixin}。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 450)
public abstract class RolePsychoSkinMixin {
    @Inject(
            method = "getTexture(Lnet/minecraft/client/network/AbstractClientPlayerEntity;)Lnet/minecraft/util/Identifier;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$rolePsychoTexture(
            AbstractClientPlayerEntity player,
            CallbackInfoReturnable<Identifier> cir
    ) {
        Identifier texture = RolePsychoSkin.textureFor(player);
        if (texture != null) {
            cir.setReturnValue(texture);
        }
    }
}
