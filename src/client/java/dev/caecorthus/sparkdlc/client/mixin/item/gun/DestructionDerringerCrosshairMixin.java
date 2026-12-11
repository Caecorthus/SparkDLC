package dev.caecorthus.sparkdlc.client.mixin.item.gun;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.item.gun.DestructionDerringer;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.gui.CrosshairRenderer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Wathe raycasts the crosshair hint on its own, with 7 blocks for a derringer: the marked derringer
 * ({@code item.gun.DestructionDerringer}) is handed its 20 blocks instead, so the hint agrees with the aim
 * ({@link DestructionDerringerAimMixin}). The Marksman crosshair inject runs inside and scales what it is handed.
 * Wathe 单独为准星提示做射线检测，德林加按 7 格：带标记的德林加（{@code item.gun.DestructionDerringer}）改为传入它的 20 格，使提示
 * 与瞄准（{@link DestructionDerringerAimMixin}）一致。精确枪手的准星注入在内层运行，按拿到的数值缩放。
 */
@Mixin(value = CrosshairRenderer.class, remap = false)
public abstract class DestructionDerringerCrosshairMixin {
    @WrapMethod(method = "getVisibleGunTarget")
    private static HitResult sparkdlc$destructionRange(PlayerEntity user, double range, Operation<HitResult> original) {
        double actual = SparkDlcServerConnection.isConfirmedServer()
                ? DestructionDerringer.range(user.getMainHandStack(), range) : range;
        return original.call(user, actual);
    }
}
