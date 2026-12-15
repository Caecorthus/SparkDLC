package dev.caecorthus.sparkdlc.client.mixin.faction.witch;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendMomentHighlightClient;
import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesGlow;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostBodyOutline;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostBodyOutlineRules;
import dev.caecorthus.sparkdlc.client.hooks.GrandWitchFearClientHooks;
import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctSuppressionClientHooks;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps Wathe instinct UI present but denies suppressed instinct rendering during Grand Witch spells.
 * 保留 wathe 本能 UI，但在大魔女法术期间拒绝被压制的本能渲染。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 1500)
public abstract class WatheClientFearInstinctMixin {
    /**
     * Outermost Obscure/Fear/swallow outline veto. MixinExtras applies {@code @WrapMethod} after every
     * {@code @Inject} and {@code @ModifyReturnValue} on WatheClient from any mod, so returning -1 without
     * {@code original.call()} also hides the trait mixin's priority-1000 HEAD answers (Impostor, Conscience and
     * always-on outlines). HEAD callbacks run in ascending mixin priority, so a HEAD veto here would run after
     * them and no priority bump can fix that. Exemptions (Final Moment, Wathe-dead viewers, witch faction) stay in
     * {@link WitchInstinctSuppressionClientHooks}; a Fiend Moment pair is exempt here, so its priority-500 HEAD answers
     * inside {@code original.call()}; so are a glowing
     * Rival Blades duellist and the Sack Ghost's lying body in an open realm, whose outlines are public. The swallow veto has no exemption, so it also beats Final Moment.
     * 最外层的障眼/恐惧/吞噬描边否决。MixinExtras 的 {@code @WrapMethod} 晚于任何模组在 WatheClient 上的全部
     * {@code @Inject} 与 {@code @ModifyReturnValue} 应用，因此不调用 {@code original.call()} 直接返回 -1，
     * 也会隐藏词条 mixin 优先级 1000 的 HEAD 结果（内鬼、善良与常驻描边）。HEAD 回调按 mixin 优先级升序执行，
     * 此处的 HEAD 否决会排在其后，提高优先级也无法解决。豁免（最终时刻、已死亡的观察者、魔女阵营）仍由
     * {@link WitchInstinctSuppressionClientHooks} 判断；魔人时刻的配对在此豁免，使其优先级 500 的 HEAD 在
     * {@code original.call()} 内作答；发光的对立双刃决斗者
     * 与里世界开启时布袋鬼的躺卧本体同样豁免，它们的描边是公开的。吞噬否决没有豁免，因此也优先于最终时刻。
     */
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$suppressInstinctHighlightDuringAreaSpell(
            Entity target,
            Operation<Integer> original
    ) {
        if (WitchInstinctSuppressionClientHooks.shouldSuppressSwallowedInstinctHighlight(target)) {
            return -1;
        }
        if (WitchInstinctSuppressionClientHooks.shouldSuppressInstinctHighlight()
                && FiendMomentHighlightClient.highlight(target) == null
                && RivalBladesGlow.glowColor(target) == null
                && SackGhostBodyOutline.color(target) == SackGhostBodyOutlineRules.NONE) {
            return -1;
        }
        return original.call(target);
    }

    @Inject(method = "isInstinctEnabled", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$disableInstinctWhenFeared(CallbackInfoReturnable<Boolean> cir) {
        if (GrandWitchFearClientHooks.shouldBlockInstinct()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isInstinctEnabledAndIsKiller()Z", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$disableKillerInstinctWhenFeared(CallbackInfoReturnable<Boolean> cir) {
        if (GrandWitchFearClientHooks.shouldBlockInstinct()) {
            cir.setReturnValue(false);
        }
    }
}
