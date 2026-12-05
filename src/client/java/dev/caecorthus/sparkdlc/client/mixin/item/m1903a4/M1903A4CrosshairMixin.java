package dev.caecorthus.sparkdlc.client.mixin.item.m1903a4;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.client.item.m1903a4.M1903A4CrosshairTargeting;
import dev.doctor4t.wathe.client.gui.CrosshairRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Swaps Wathe's plain crosshair for its target crosshair while a loaded, ready M1903A4 in the main hand points at a
 * visible player (Wathe's revolver pair, no new textures); since owner 2026-12-05 the rifle fires on left click, so
 * the hint no longer waits for the rifle to be raised. The single {@code CROSSHAIR} read is shared with the AXMC,
 * Taser, Hunter shotgun, Shriek Gun, Clock and Swordfish hints; MixinExtras chains them, and each only answers for its
 * own item. While the rifle's scope is up the scope draws instead of this method, and the rule says no anyway.
 * Presentation only: the server decides every shot.
 * 当主手中已装弹且可开火的 M1903A4 指向可见玩家时，把 Wathe 的普通准星换成目标准星（Wathe 左轮的一对准星，不新增贴图）；
 * 自所有者 2026-12-05 起步枪改为左键开火，因此提示不再等待举枪。唯一一次 {@code CROSSHAIR} 读取与 AXMC、电击枪、猎人霰弹枪、
 * 啸音铳、时钟和剑鱼提示共用；MixinExtras 会串联它们，且各自只处理自己的道具。步枪开镜时由瞄准镜绘制而不调用本方法，规则
 * 本身也会拒绝。仅用于展示：每一枪都由服务端判定。
 */
@Mixin(CrosshairRenderer.class)
public abstract class M1903A4CrosshairMixin {
    @ModifyExpressionValue(
            method = "renderCrosshair",
            at = @At(
                    value = "FIELD",
                    target = "Ldev/doctor4t/wathe/client/gui/CrosshairRenderer;CROSSHAIR:Lnet/minecraft/util/Identifier;"
            )
    )
    private static Identifier sparkdlc$showM1903a4TargetCrosshair(
            Identifier original,
            MinecraftClient client,
            ClientPlayerEntity player,
            DrawContext context,
            RenderTickCounter tickCounter
    ) {
        return M1903A4CrosshairTargeting.showsTargetCrosshair(player)
                ? M1903A4CrosshairTargeting.TARGET_CROSSHAIR
                : original;
    }
}
