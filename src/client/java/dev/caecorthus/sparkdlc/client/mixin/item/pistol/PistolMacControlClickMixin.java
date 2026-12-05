package dev.caecorthus.sparkdlc.client.mixin.item.pistol;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.item.pistol.PistolLeftClick;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * macOS Ctrl + left click with a pistol, as for the AXMC ({@code UsecMacControlClickMixin}): vanilla turns a Ctrl +
 * left press into a right press on macOS, and sprint is Left Ctrl, so a Mac player sprinting with a pistol would no
 * longer shoot. This answers false for vanilla's one {@code IS_SYSTEM_MAC} read only when
 * {@code PistolLeftClick.keepsMacLeftPress} says so (a left press, no screen, a pistol in the main hand, no remapped
 * release pending); releases are never touched. It chains with every other answer for the same read.
 * macOS 上持手枪的 Ctrl + 左键，同 AXMC（{@code UsecMacControlClickMixin}）：原版在 macOS 上把 Ctrl + 左键按下变成右键按下，
 * 而疾跑是左 Ctrl，因此 Mac 玩家疾跑中持手枪将无法开枪。仅当 {@code PistolLeftClick.keepsMacLeftPress} 判定（左键按下、无界面、
 * 主手持手枪、没有待重映射的松开）时，本钩子让原版那一次 {@code IS_SYSTEM_MAC} 读取返回 false；从不改动松开。它与同一读取上的
 * 其他应答串联。
 */
@Mixin(Mouse.class)
public abstract class PistolMacControlClickMixin {
    @Shadow
    private int controlLeftClicks;

    @ModifyExpressionValue(method = "onMouseButton",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/MinecraftClient;IS_SYSTEM_MAC:Z",
                    opcode = Opcodes.GETSTATIC))
    private boolean sparkdlc$keepPistolLeftPressOnMac(boolean systemMac,
                                                        @Local(argsOnly = true, ordinal = 0) int button,
                                                        @Local(argsOnly = true, ordinal = 1) int action) {
        return systemMac && !PistolLeftClick.keepsMacLeftPress(MinecraftClient.getInstance(), button, action,
                controlLeftClicks);
    }
}
