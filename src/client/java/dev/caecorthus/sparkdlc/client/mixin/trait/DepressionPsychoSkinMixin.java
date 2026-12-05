package dev.caecorthus.sparkdlc.client.mixin.trait;

import dev.caecorthus.sparkdlc.client.trait.render.DepressionPsychoTextures;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives Depression psycho players the Depression trait's grayscale skin in place of Wathe's psycho skin.
 * 抑郁疯魔玩家显示抑郁词条的灰度疯魔皮肤，取代 Wathe 的疯魔皮肤。
 *
 * <p>Wathe sets its psycho skin with a cancelling HEAD inject on getTexture, and that early return skips every
 * RETURN hook (Mixin finds every injection point before any injector writes code). So this is a cancelling HEAD
 * inject too, with a priority below Wathe's 1000: HEAD callbacks run in ascending priority, so it answers first.
 * The first-person arm is {@link DepressionPsychoArmSkinMixin}, which must instead run after Wathe's arm hook.
 * <p>Wathe 用 getTexture 上可取消的 HEAD 注入设置疯魔皮肤，这次提前返回会跳过所有 RETURN 钩子（Mixin 在任何注入器写入
 * 代码之前就找好了全部注入点）。因此这里同样是可取消的 HEAD 注入，优先级低于 Wathe 的 1000：HEAD 回调按优先级从低到高
 * 执行，所以由它先作答。第一人称手臂见 {@link DepressionPsychoArmSkinMixin}，它反而必须在 Wathe 的手臂钩子之后执行。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 500)
public abstract class DepressionPsychoSkinMixin {
    @Inject(
            method = "getTexture(Lnet/minecraft/client/network/AbstractClientPlayerEntity;)Lnet/minecraft/util/Identifier;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$depressionPsychoTexture(
            AbstractClientPlayerEntity player,
            CallbackInfoReturnable<Identifier> cir
    ) {
        Identifier texture = depressionPsychoTexture(player);
        if (texture != null) {
            cir.setReturnValue(texture);
        }
    }

    /*
     * The grey skin is a variant of Wathe's psycho skin, so it also needs Wathe psycho, read through getPsychoTicks()
     * rather than the field. Depression psycho holds Wathe psycho on for its whole run, so real players are unchanged,
     * and a look query that reads that player's Wathe psycho as off (the Magician puppet stand-in) gets no
     * grey skin either.
     * 灰度皮肤是 Wathe 疯魔皮肤的变体，因此同样要求 Wathe 疯魔，且经 getPsychoTicks() 读取而非字段。抑郁疯魔全程维持
     * Wathe 疯魔，真实玩家不受影响；而把该玩家的 Wathe 疯魔读作关闭的外观查询（魔术师皮套替身）也不会得到灰度皮肤。
     */
    private static Identifier depressionPsychoTexture(AbstractClientPlayerEntity player) {
        if (!SparkDlcServerConnection.isConfirmedServer()
                || !TraitPlayerComponent.KEY.get(player).isDepressionPsychoActive()
                || PlayerPsychoComponent.KEY.get(player).getPsychoTicks() <= 0) {
            return null;
        }
        return DepressionPsychoTextures.forModel(player.getSkinTextures().model());
    }
}
