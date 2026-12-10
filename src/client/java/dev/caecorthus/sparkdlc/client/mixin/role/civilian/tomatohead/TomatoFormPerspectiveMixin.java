/*
 * Derived from StarRailExpress TomatoHeadClientHandle at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.civilian.tomatohead;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoFormView;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forced third person (back) for the local player in the tomato form (owner 2026-12-09: "期间强制第三人称"). Wathe's
 * {@code GameOptionsMixin} answers {@code FIRST_PERSON} from {@code getPerspective} for every player who is not in
 * creative mode and suppresses the toggle key in a round, so writing the option would change nothing; this is a
 * second {@code @ModifyReturnValue} on the same RETURN. Priority 1100: mixins apply in ascending priority and each
 * modifier is inserted right before the RETURN, so this one runs after Wathe's (1000) and has the last word. Only the
 * read is changed, never the stored option: the player's own perspective is back with the first read after the form
 * ends, and nothing has to be restored after a disconnect. The hand pass, the crosshair and the drawing of the camera
 * entity all read this method, so they follow. Vanilla target, remap = true.
 * 处于西红柿形态的本地玩家强制第三人称（背后）（所有者 2026-12-09：“期间强制第三人称”）。Wathe 的 {@code GameOptionsMixin} 让
 * {@code getPerspective} 对所有非创造模式玩家返回 {@code FIRST_PERSON}，并在对局中压制切换键，因此写入选项不会有任何效果；这里是同一
 * RETURN 上的第二个 {@code @ModifyReturnValue}。优先级 1100：mixin 按优先级升序应用，每个修改器都插在 RETURN 之前，因此本修改器在
 * Wathe 的（1000）之后运行，拥有最终决定权。只改变读取，从不改动保存的选项：形态结束后的第一次读取即恢复玩家自己的视角，断线后也无需
 * 恢复任何东西。手部绘制、准星与镜头实体的绘制都读取本方法，因此随之变化。原版目标，remap = true。
 */
@Mixin(value = GameOptions.class, priority = 1100)
public abstract class TomatoFormPerspectiveMixin {
    @ModifyReturnValue(method = "getPerspective", at = @At("RETURN"))
    private Perspective sparkdlc$forceTomatoFormThirdPerson(Perspective original) {
        return TomatoFormView.forcesThirdPerson() ? Perspective.THIRD_PERSON_BACK : original;
    }
}
