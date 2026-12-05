package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import dev.caecorthus.sparkdlc.client.compat.tacz.TaczSharedKeys;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Presses and clicks every key binding on a key that TACZ Refabricated shares ({@link TaczSharedKeys}); only applied
 * when TACZ is loaded ({@code SparkDlcClientMixinPlugin}). Vanilla handles the one binding its key table holds; the
 * TAIL hooks handle the others on that key.
 *
 * <p>Each hook pair compares with what the binding was at HEAD, and the high priority puts the pair around the hooks
 * of other mods: a binding that vanilla or a key-conflict mod already pressed or clicked is left alone, so nothing is
 * clicked twice (two clicks of the use key would use an item twice in one tick) and a toggled sneak or sprint key is
 * not toggled back. A call that an earlier hook cancels (the Engineer stun drops presses at HEAD) never reaches TAIL.</p>
 *
 * 让 TACZ Refabricated 所共用按键上的每个按键绑定都被按下、被点击（{@link TaczSharedKeys}）；仅在加载了 TACZ 时应用
 * （{@code SparkDlcClientMixinPlugin}）。原版处理按键表里的那一个绑定，TAIL 钩子处理该按键上的其余绑定。
 *
 * <p>每对钩子都与 HEAD 时的状态比较，较高的优先级使这对钩子包在其他模组的钩子外层：原版或按键冲突模组已经按下、点击过的绑定
 * 不再处理，因此不会重复点击（使用键被点两次会在同一刻使用两次物品），切换式的潜行、疾跑键也不会被切回去。被更早的钩子取消的
 * 调用（工程师定身在 HEAD 丢弃按键）不会到达 TAIL。</p>
 */
@Mixin(value = KeyBinding.class, priority = 2000)
public abstract class TaczSharedKeyBindingMixin {
    @Shadow
    private int timesPressed;
    @Shadow
    private boolean pressed;

    @Unique
    private static KeyBinding[] sparkdlc$clickSharers;
    @Unique
    private static int[] sparkdlc$clicksBefore;
    @Unique
    private static KeyBinding[] sparkdlc$holdSharers;
    @Unique
    private static boolean[] sparkdlc$heldBefore;

    @Inject(method = "onKeyPressed", at = @At("HEAD"))
    private static void sparkdlc$rememberClicks(InputUtil.Key key, CallbackInfo ci) {
        KeyBinding[] sharers = TaczSharedKeys.sharers(key);
        sparkdlc$clickSharers = sharers;
        if (sharers == null) {
            return;
        }
        int[] before = new int[sharers.length];
        for (int i = 0; i < sharers.length; i++) {
            before[i] = ((TaczSharedKeyBindingMixin) (Object) sharers[i]).timesPressed;
        }
        sparkdlc$clicksBefore = before;
    }

    @Inject(method = "onKeyPressed", at = @At("TAIL"))
    private static void sparkdlc$clickEverySharer(InputUtil.Key key, CallbackInfo ci) {
        KeyBinding[] sharers = sparkdlc$clickSharers;
        sparkdlc$clickSharers = null;
        if (sharers == null) {
            return;
        }
        int[] before = sparkdlc$clicksBefore;
        for (int i = 0; i < sharers.length; i++) {
            TaczSharedKeyBindingMixin sharer = (TaczSharedKeyBindingMixin) (Object) sharers[i];
            if (sharer.timesPressed == before[i]) {
                sharer.timesPressed++;
            }
        }
    }

    @Inject(method = "setKeyPressed", at = @At("HEAD"))
    private static void sparkdlc$rememberHeld(InputUtil.Key key, boolean pressed, CallbackInfo ci) {
        KeyBinding[] sharers = TaczSharedKeys.sharers(key);
        sparkdlc$holdSharers = sharers;
        if (sharers == null) {
            return;
        }
        boolean[] before = new boolean[sharers.length];
        for (int i = 0; i < sharers.length; i++) {
            before[i] = ((TaczSharedKeyBindingMixin) (Object) sharers[i]).pressed;
        }
        sparkdlc$heldBefore = before;
    }

    @Inject(method = "setKeyPressed", at = @At("TAIL"))
    private static void sparkdlc$holdEverySharer(InputUtil.Key key, boolean pressed, CallbackInfo ci) {
        KeyBinding[] sharers = sparkdlc$holdSharers;
        sparkdlc$holdSharers = null;
        if (sharers == null) {
            return;
        }
        boolean[] before = sparkdlc$heldBefore;
        for (int i = 0; i < sharers.length; i++) {
            // Through setPressed, so a toggled sneak or sprint key keeps its own meaning of a press.
            // 经由 setPressed，切换式的潜行、疾跑键因此保有它自己对“按下”的解释。
            if (((TaczSharedKeyBindingMixin) (Object) sharers[i]).pressed == before[i]) {
                sharers[i].setPressed(pressed);
            }
        }
    }

    @Inject(method = "updateKeysByCode", at = @At("TAIL"))
    private static void sparkdlc$regroupAfterRebuild(CallbackInfo ci) {
        TaczSharedKeys.markStale();
    }

    @Inject(method = "setBoundKey", at = @At("TAIL"))
    private void sparkdlc$regroupAfterRebind(InputUtil.Key boundKey, CallbackInfo ci) {
        TaczSharedKeys.markStale();
    }
}
