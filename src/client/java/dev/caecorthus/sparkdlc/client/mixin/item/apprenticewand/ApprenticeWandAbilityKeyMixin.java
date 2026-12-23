package dev.caecorthus.sparkdlc.client.mixin.item.apprenticewand;

import dev.caecorthus.sparkdlc.client.item.apprenticewand.ApprenticeWandClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Apprentice Wand's spell switch on Role Skill 1, NoellesRoles' shared ability key (owner 2026-12-08): an item
 * hook ahead of every role, so any holder can switch. While {@link ApprenticeWandClient#ownsAbilityKey} holds (a
 * living participant with a wand in the MAIN hand), {@code wasPressed} drains the queued presses into one spell switch
 * and reads false, and {@code isPressed} reads false. Cancelling at HEAD returns before the RETURN hooks on these
 * methods ({@code KeyBindingFearSkillMixin}'s capture into {@code AbilityKeyBridge}, the Seeker's Taotie claim), as
 * the Control Expert stun does, so neither NoellesRoles' own ability tick, nor the mod's role-ordered chain in
 * {@code RoleClientLifecycle.registerSharedAbilityKey}, nor a hold-to-use role (Demon Hunter, Undercover) sees the press:
 * the holder's own role ability does not fire with the switch. Every other key, and this key without a wand in the
 * main hand, is untouched.
 * 见习法杖在“职业技能 1”（NoellesRoles 共享技能键）上的法术切换（所有者 2026-12-08）：位于所有职业之前的物品钩子，任何
 * 持有者都能切换。{@link ApprenticeWandClient#ownsAbilityKey} 成立时（主手持法杖的存活参与者），{@code wasPressed} 把排队的
 * 按下合并为一次法术切换并读作 false，{@code isPressed} 读作 false。在 HEAD 取消会先于这些方法上的 RETURN 钩子返回
 * （{@code KeyBindingFearSkillMixin} 向 {@code AbilityKeyBridge} 的记录、搜寻者的饕餮认领），与控场专家眩晕相同，因此
 * NoellesRoles 自身的技能 tick、{@code RoleClientLifecycle.registerSharedAbilityKey} 中按职业排序的分支链、按住型职业（猎魔人、
 * 卧底）都看不到这次按下：持有者自己的职业技能不会随切换一起触发。其他按键，以及主手没有法杖时的该键，均不受影响。
 */
@Mixin(KeyBinding.class)
public abstract class ApprenticeWandAbilityKeyMixin {
    @Shadow
    private int timesPressed;

    @Shadow
    private boolean pressed;

    @Inject(method = "wasPressed", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$switchWandSpell(CallbackInfoReturnable<Boolean> cir) {
        if (!ApprenticeWandClient.ownsAbilityKey((KeyBinding) (Object) this)) {
            return;
        }
        boolean queued = timesPressed > 0;
        timesPressed = 0;
        ApprenticeWandClient.onAbilityKey(queued, pressed);
        cir.setReturnValue(false);
    }

    @Inject(method = "isPressed", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$hideHeldAbilityKey(CallbackInfoReturnable<Boolean> cir) {
        if (ApprenticeWandClient.ownsAbilityKey((KeyBinding) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
