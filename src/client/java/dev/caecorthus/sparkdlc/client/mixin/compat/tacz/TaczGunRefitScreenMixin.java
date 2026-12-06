package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit.RefitAttachmentList;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TACZ Refabricated's refit screen fills its top-right attachment column in
 * {@code GunRefitScreen.addInventoryAttachmentButtons()}, which its {@code init} calls on every (re)build, from the
 * attachment items in the player's inventory. While the gun in hand is the preview gun of a team fight refit, that
 * column lists every attachment the server's catalog offers the gun instead ({@link RefitAttachmentList#replace},
 * owner 2026-12-05) and TACZ's own fill is skipped. For any other gun the hook reads the held stack's marker and
 * returns: the screen is untouched.
 *
 * <p>The method is TACZ's own, so its name is the same in every environment and is given as a string that is not
 * remapped. What the handler uses of the screen is inherited from vanilla {@code Screen} ({@code width},
 * {@code addDrawableChild}, {@code init}, which TACZ overrides) and is named differently in production; it is reached
 * through this class extending {@code Screen}, so those references are remapped with the rest of the mod.</p>
 *
 * <p>Not a public API of TACZ: {@code @Pseudo}, {@code remap = false}, {@code require = 0}. Without TACZ, or with a
 * renamed seam, nothing is applied.</p>
 *
 * TACZ Refabricated 的改枪界面在 {@code GunRefitScreen.addInventoryAttachmentButtons()} 中填充右上角的配件列（其 {@code init}
 * 每次构建、重建都会调用它），内容取自玩家物品栏里的配件物品。手持团队战改装的预览枪时，这一列改为列出服务端目录为该枪提供的全部配件
 * （{@link RefitAttachmentList#replace}，所有者 2026-12-05），并跳过 TACZ 自己的填充。对其他任何枪，这个钩子只读取手持物品上的
 * 标记便返回：界面不受影响。
 *
 * <p>该方法是 TACZ 自己的，因此在任何环境下名称都相同，这里以不参与重映射的字符串给出。处理方法用到的界面成员继承自原版
 * {@code Screen}（{@code width}、{@code addDrawableChild}，以及被 TACZ 重写的 {@code init}），它们在正式环境中的名称不同；
 * 这里让本类继承 {@code Screen} 来访问，这些引用便与模组的其余部分一起被重映射。</p>
 *
 * <p>并非 TACZ 的公开 API：{@code @Pseudo}、{@code remap = false}、{@code require = 0}。没有 TACZ 或接缝改名时什么都不应用。</p>
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.client.gui.GunRefitScreen", remap = false)
public abstract class TaczGunRefitScreenMixin extends Screen {
    protected TaczGunRefitScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "addInventoryAttachmentButtons()V", at = @At("HEAD"), cancellable = true, require = 0,
            remap = false)
    private void sparkdlc$listCatalogAttachments(CallbackInfo ci) {
        if (RefitAttachmentList.replace(this.width, widget -> this.addDrawableChild(widget), () -> this.init())) {
            ci.cancel();
        }
    }
}
