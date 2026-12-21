package dev.caecorthus.sparkdlc.client.mixin.item.handcuffs;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffsInputClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The keys Handcuffs release for the local wearer ({@link HandcuffsInputClient}: attack, use, hotbar, pick-item,
 * swap-hands and drop). RETURN hooks that only turn true into false, like the Decree Mage's hands
 * ({@code KeyBindingDecreeHandsMixin}): the original {@code wasPressed} has already taken the press off the queue, so
 * nothing fires when the cuffs come off. How it sits with the other hooks on these two methods:
 * <ul>
 *   <li>a lock that cancels at HEAD (Engineer and Control Expert stuns, the time stop, the Priest's sequence) returns
 *   before any RETURN hook, so a stunned wearer's use press is not seen and asks for no lock-picking;</li>
 *   <li>the other RETURN hooks (Wathe's key restrictions, the decrees, the instinct gates, the Kidnapper and Partygoer
 *   locks at priority 5000) also only turn true into false, so their order against this one changes no result; this
 *   one is listed last in this mod's config, so it runs after the mod's other hooks of default priority and sees a
 *   use press only if none of them released it;</li>
 *   <li>the weapons' hooks in {@code MinecraftClient} ({@code handleInputEvents}, {@code doAttack},
 *   {@code handleBlockBreaking}) are fed by these two methods, so they see no press and need no line of their own.</li>
 * </ul>
 * 手铐为本地佩戴者松开的按键（{@link HandcuffsInputClient}：攻击、使用、快捷栏、选取物品、换手与丢弃）。与律令法师的双手
 * （{@code KeyBindingDecreeHandsMixin}）一样是只会把 true 改成 false 的 RETURN 钩子：原版 {@code wasPressed} 已把这次按下从队列中
 * 取走，因此手铐取下时不会补发。它与这两个方法上其他钩子的关系：在 HEAD 取消的锁（工程师与控场专家的眩晕、时停、神父流程）会在任何
 * RETURN 钩子之前返回，因此被定住的佩戴者按下使用键不会被看到，也不会请求开锁；其他 RETURN 钩子（Wathe 的按键限制、律令、本能闸门、
 * 优先级 5000 的绑匪与派对客锁）同样只会把 true 改成 false，因此它们与本钩子的先后不改变任何结果；本钩子列在本模组配置的最后，
 * 在本模组其他默认优先级的钩子之后执行，只有它们都没有松开使用键时才会看到这次按下；{@code MinecraftClient} 中各武器的钩子（{@code handleInputEvents}、
 * {@code doAttack}、{@code handleBlockBreaking}）都由这两个方法供数，因此它们看不到按下，无需各自加判断。
 */
@Mixin(KeyBinding.class)
public abstract class HandcuffsKeyBindingMixin {
    @ModifyReturnValue(method = "isPressed", at = @At("RETURN"))
    private boolean sparkdlc$releaseCuffedHeldKey(boolean original) {
        return HandcuffsInputClient.held((KeyBinding) (Object) this, original);
    }

    @ModifyReturnValue(method = "wasPressed", at = @At("RETURN"))
    private boolean sparkdlc$releaseCuffedClick(boolean original) {
        return HandcuffsInputClient.clicked((KeyBinding) (Object) this, original);
    }
}
