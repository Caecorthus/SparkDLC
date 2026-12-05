package dev.caecorthus.sparkdlc.client.mixin.input;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.input.combo.KeyCombos;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * {@link KeyBinding} side of key combinations; the rules live in {@link KeyCombos}.
 *
 * <p>Delivery: vanilla presses and clicks the one binding its key table holds for a key. {@link KeyCombos#rebuild}
 * keeps combinations out of that table, and the two HEAD hooks here deliver a press to the active combinations and
 * then cancel, so the plain binding on that key gets nothing; a press that belongs to the plain side runs through
 * vanilla untouched. A release reaches the combinations here and the plain binding in vanilla.</p>
 *
 * <p>This mixin is listed after {@code KeyBindingGateMixin}, so the Engineer stun, which drops a press at the HEAD of
 * {@code onKeyPressed}, is asked first (hooks of one priority at one point run in config order). The other key rules
 * of Wathe and of the mod read {@code isPressed} / {@code wasPressed}, which a combination goes through like any
 * binding. {@code TaczSharedKeyBindingMixin} (only with TACZ) hooks the same two methods with a HEAD / TAIL pair;
 * it only handles plain bindings, and when a hook here cancels, its TAIL does not run and what its HEAD may have
 * noted is replaced at the next call, so the two do not depend on which HEAD runs first.</p>
 *
 * 组合键在 {@link KeyBinding} 上的部分；规则见 {@link KeyCombos}。
 *
 * <p>分发：原版只按下、点击按键表中该按键对应的那一个绑定。{@link KeyCombos#rebuild} 不让组合键留在表里；这里的两个 HEAD 钩子把
 * 按下交给生效的组合键后取消调用，于是该按键上的普通绑定什么都收不到；属于普通绑定一方的按下由原版照常处理。松开时，组合键在
 * 这里处理，普通绑定由原版处理。</p>
 *
 * <p>本 mixin 排在 {@code KeyBindingGateMixin} 之后，因此在 {@code onKeyPressed} 的 HEAD 丢弃按下的工程师定身先被询问（同一优先级、
 * 同一注入点的钩子按配置顺序执行）。Wathe 与本模组的其他按键规则读取的是 {@code isPressed} / {@code wasPressed}，组合键与任何绑定
 * 一样要经过它们。{@code TaczSharedKeyBindingMixin}（仅在有 TACZ 时）以一对 HEAD / TAIL 钩子挂在同样两个方法上；它只处理普通
 * 绑定，而这里的钩子取消调用时，它的 TAIL 不会执行，它的 HEAD 可能记下的状态会在下一次调用时被覆盖，因此两者不依赖哪个 HEAD
 * 先执行。</p>
 */
@Mixin(KeyBinding.class)
public abstract class KeyBindingComboMixin {
    @Shadow
    @Final
    private static Map<String, KeyBinding> KEYS_BY_ID;
    @Shadow
    @Final
    private static Map<InputUtil.Key, KeyBinding> KEY_TO_BINDINGS;
    @Shadow
    private int timesPressed;

    /**
     * The game calls {@code setKeyPressed(key, true)} and then {@code onKeyPressed(key)} for one press event; the
     * first of the two settles who owns the key ({@link KeyCombos#pressTargets}), the second finds the same answer.
     * 游戏为一次按下事件先调用 {@code setKeyPressed(key, true)} 再调用 {@code onKeyPressed(key)}；前者决定按键归谁
     * （{@link KeyCombos#pressTargets}），后者得到相同的答案。
     */
    @Inject(method = "onKeyPressed", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$clickCombos(InputUtil.Key key, CallbackInfo ci) {
        KeyBinding[] targets = KeyCombos.pressTargets(key);
        if (targets == null) {
            return;
        }
        for (KeyBinding combo : targets) {
            ((KeyBindingComboMixin) (Object) combo).timesPressed++;
        }
        ci.cancel();
    }

    @Inject(method = "setKeyPressed", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$holdCombos(InputUtil.Key key, boolean pressed, CallbackInfo ci) {
        if (!pressed) {
            KeyBinding[] combos = KeyCombos.keyReleased(key);
            if (combos != null) {
                for (KeyBinding combo : combos) {
                    combo.setPressed(false);
                }
            }
            return;
        }
        KeyBinding[] targets = KeyCombos.pressTargets(key);
        if (targets == null) {
            return;
        }
        // Through setPressed, so a toggled sneak or sprint key given a combination still toggles.
        // 经由 setPressed，被设为组合键的切换式潜行、疾跑键仍然是切换。
        for (KeyBinding combo : targets) {
            combo.setPressed(true);
        }
        ci.cancel();
    }

    /**
     * A screen closed and vanilla reads the keyboard again, by key alone: each binding is only pressed when a press
     * of its key would reach it now ({@link KeyCombos#receives}). Wrapped rather than corrected afterwards, because a
     * toggled sneak or sprint key takes every {@code setPressed(true)} as a toggle.
     * 界面关闭后原版只按按键重新读取键盘：每个绑定只有在此刻按下其按键会到达它时才被按下（{@link KeyCombos#receives}）。这里包裹
     * 该调用而不是事后纠正，因为切换式的潜行、疾跑键会把每一次 {@code setPressed(true)} 都当作一次切换。
     */
    @WrapOperation(
            method = "updatePressedStates",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;setPressed(Z)V")
    )
    private static void sparkdlc$rereadWithModifiers(KeyBinding binding, boolean pressed, Operation<Void> original) {
        original.call(binding, pressed && KeyCombos.receives(binding));
    }

    @Inject(method = "unpressAll", at = @At("TAIL"))
    private static void sparkdlc$forgetKeyOwners(CallbackInfo ci) {
        KeyCombos.forgetOwners();
    }

    @Inject(method = "updateKeysByCode", at = @At("TAIL"))
    private static void sparkdlc$keepCombosOutOfTheKeyTable(CallbackInfo ci) {
        KeyCombos.rebuild(KEYS_BY_ID.values(), KEY_TO_BINDINGS);
    }

    @Inject(method = "setBoundKey", at = @At("TAIL"))
    private void sparkdlc$modifiersFollowTheKey(InputUtil.Key boundKey, CallbackInfo ci) {
        KeyCombos.onRebound((KeyBinding) (Object) this, boundKey);
    }

    @ModifyReturnValue(method = "getBoundKeyLocalizedText", at = @At("RETURN"))
    private Text sparkdlc$nameWithModifiers(Text original) {
        return KeyCombos.label((KeyBinding) (Object) this, original);
    }

    /**
     * "Bound to the same input": the conflict mark of the Controls screen, and how Wathe ({@code shouldSuppressKey})
     * and the Kidnapper lock extend a locked key to every binding on it. The same key with other modifiers is another
     * input, so Alt + T is neither a conflict with chat on T nor locked with it; a locked binding stays locked
     * whatever its own combination is, since it equals itself.
     * “绑定在同一个输入上”：既是按键设置界面的冲突标记，也是 Wathe（{@code shouldSuppressKey}）和绑匪锁把被锁按键扩展到其上所有
     * 绑定的依据。按键相同但修饰键不同是另一个输入，所以 Alt + T 既不与 T 上的聊天键冲突，也不随它一起被锁；被锁的绑定无论自己
     * 设了什么组合键都仍然被锁，因为它与自身相等。
     */
    @ModifyReturnValue(method = "equals(Lnet/minecraft/client/option/KeyBinding;)Z", at = @At("RETURN"))
    private boolean sparkdlc$sameModifiers(boolean original, KeyBinding other) {
        return original && KeyCombos.modifiersOf((KeyBinding) (Object) this) == KeyCombos.modifiersOf(other);
    }

    /** Decides whether the Controls screen offers "Reset". / 决定按键设置界面是否提供“重置”。 */
    @ModifyReturnValue(method = "isDefault", at = @At("RETURN"))
    private boolean sparkdlc$defaultModifiers(boolean original) {
        KeyBinding self = (KeyBinding) (Object) this;
        return original && KeyCombos.modifiersOf(self) == KeyCombos.defaultOf(self);
    }

    @ModifyReturnValue(method = "matchesKey", at = @At("RETURN"))
    private boolean sparkdlc$keyMatchesWithModifiers(boolean original) {
        return original && KeyCombos.receives((KeyBinding) (Object) this);
    }

    @ModifyReturnValue(method = "matchesMouse", at = @At("RETURN"))
    private boolean sparkdlc$mouseMatchesWithModifiers(boolean original) {
        return original && KeyCombos.receives((KeyBinding) (Object) this);
    }
}
