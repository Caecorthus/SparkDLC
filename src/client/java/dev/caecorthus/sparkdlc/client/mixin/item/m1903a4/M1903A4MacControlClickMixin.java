package dev.caecorthus.sparkdlc.client.mixin.item.m1903a4;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.item.m1903a4.M1903A4FireInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * macOS Ctrl + left-click with the M1903A4 (client intent only). Vanilla's Ctrl-click branch would turn a sprinting
 * (Left Ctrl) left click into a right click, which raises the scope instead of firing; this answers false for its one
 * {@code IS_SYSTEM_MAC} read only when {@code M1903A4FireInput.keepsMacLeftPress} says so, chaining with the M16A4,
 * launcher, AXMC, M32A1, Gohei and Death Ray answers for the same read. Releases are never touched.
 * macOS 上持 M1903A4 的 Ctrl + 左键（仅为客户端意图）。原版 Ctrl 点击分支会把疾跑（左 Ctrl）时的左键变成右键，于是举镜而不是
 * 开火；仅当 {@code M1903A4FireInput.keepsMacLeftPress} 判定时，本钩子让那一次 {@code IS_SYSTEM_MAC} 读取返回 false，并与
 * 同一读取上的 M16A4、炮筒、AXMC、M32A1、御币与死亡射线应答串联。从不改动松开。
 */
@Mixin(Mouse.class)
public abstract class M1903A4MacControlClickMixin {
    @Shadow
    private int controlLeftClicks;

    @ModifyExpressionValue(method = "onMouseButton",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/MinecraftClient;IS_SYSTEM_MAC:Z",
                    opcode = Opcodes.GETSTATIC))
    private boolean sparkdlc$keepM1903a4LeftPressOnMac(boolean systemMac,
                                                       @Local(argsOnly = true, ordinal = 0) int button,
                                                       @Local(argsOnly = true, ordinal = 1) int action) {
        return systemMac && !M1903A4FireInput.keepsMacLeftPress(MinecraftClient.getInstance(), button, action,
                controlLeftClicks);
    }
}
