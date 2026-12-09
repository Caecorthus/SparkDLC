package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.compat.tacz.TaczSharedKeys;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit.RefitPresetPanel;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TACZ Refabricated's press dispatch ({@code GunInputHandler.onPress}) walks its key bindings and runs the action of
 * each one bound to the pressed key. It reads the bound key and nothing else, so no key lock reached it, and its
 * unload key, asked first and on the same R as reload, always won. Here a binding that
 * {@link TaczSharedKeys#allowsPress(KeyBinding)} refuses (one that does not read as held) reports no key for that one
 * comparison, and the walk goes on to the next binding. With unload on its default key combination Alt+R, a plain R
 * holds only the reload key and reloads; Alt+R holds only the unload key and unloads.
 *
 * <p>Not a public API of TACZ: {@code @Pseudo}, {@code remap = false}, {@code require = 0}. Without TACZ, or with a
 * renamed seam, nothing is applied.</p>
 *
 * TACZ Refabricated 的按下分发（{@code GunInputHandler.onPress}）遍历它的按键绑定，执行每个绑定在所按按键上的绑定的动作。
 * 它只读取绑定的按键，因此任何按键锁都管不到它；而排在最前、又与换弹同在 R 上的卸弹键总是先被执行。这里让
 * {@link TaczSharedKeys#allowsPress(KeyBinding)} 拒绝的绑定（没有读作“按住”的绑定）在这一次比较中报告“无按键”，遍历继续到
 * 下一个绑定。卸弹键处于默认组合键 Alt+R 时：单按 R 只按住换弹键，于是换弹；Alt+R 只按住卸弹键，于是卸弹。
 *
 * <p>并非 TACZ 的公开 API：{@code @Pseudo}、{@code remap = false}、{@code require = 0}。没有 TACZ 或接缝改名时什么都不应用。</p>
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.client.input.GunInputHandler", remap = false)
public abstract class TaczGunInputHandlerMixin {
    @WrapOperation(
            method = "onPress",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/fabricmc/fabric/api/client/keybinding/v1/KeyBindingHelper;getBoundKeyOf",
                    remap = false
            ),
            require = 0,
            remap = false
    )
    private static InputUtil.Key sparkdlc$gatePressAction(KeyBinding binding, Operation<InputUtil.Key> original) {
        return TaczSharedKeys.allowsPress(binding) ? original.call(binding) : InputUtil.UNKNOWN_KEY;
    }

    /**
     * TACZ closes its refit screen on a press of its refit key (Z), read from the raw key event after the screen has
     * handled it ({@code closeRefitScreen}). While a text field of the refit preset panel has the keyboard that press
     * is typing, so the screen stays open (owner 2026-12-09, refit presets).
     * TACZ 在改枪键（Z）按下时关闭改枪界面，读取的是界面处理之后的原始按键事件（{@code closeRefitScreen}）。改枪方案面板的输入框
     * 占有键盘时，这次按键是在打字，因此界面保持打开（所有者 2026-12-09，改枪方案）。
     */
    @Inject(method = "closeRefitScreen", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void sparkdlc$keepRefitScreenWhileTyping(CallbackInfoReturnable<Boolean> cir) {
        if (RefitPresetPanel.isTyping()) {
            cir.setReturnValue(false);
        }
    }
}
