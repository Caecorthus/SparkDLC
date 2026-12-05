package dev.caecorthus.sparkdlc.client.mixin.role.killer.natsume;

import dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeInventoryUi;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Attaches 夏目安安's hypnosis target row ({@link NatsumeInventoryUi}) to Wathe's in-round inventory, the same seam as
 * the Witch Maiden's {@code WitchMaidenInventoryScreenMixin}, and refreshes its roster and page at the head of every
 * render. Its raw-role gate and the Witch Maiden's exclude each other, so at most one of them fills the shared head
 * row. Display only.
 * 将夏目安安的催眠目标行（{@link NatsumeInventoryUi}）挂到 Wathe 局内背包，接缝与巫女的
 * {@code WitchMaidenInventoryScreenMixin} 相同，并在每次 render 开头刷新其名单与页码。它与巫女的真实职业门槛互斥，因此共用的
 * 头像行至多由其中一个填写。仅为显示。
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class NatsumeInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Unique
    private NatsumeInventoryUi sparkdlc$natsumeUi;

    protected NatsumeInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    // Keep Yarn: remapJar emits the intermediary form verifyUpstreamMixinSelectors checks. RETURN, not TAIL: Wathe's
    // init returns early when the shop is empty, and a TAIL hook then never ran.
    // 保持 Yarn：remapJar 生成 verifyUpstreamMixinSelectors 校验的 intermediary 形式。使用 RETURN 而非 TAIL：商店为空时
    // Wathe 的 init 会提前返回，TAIL 钩子因此不会执行。
    @Inject(method = "init()V", at = @At("RETURN"))
    private void sparkdlc$attachNatsumeUi(CallbackInfo ci) {
        sparkdlc$natsumeUi = NatsumeInventoryUi.attach((LimitedInventoryScreen) (Object) this, this::addDrawableChild);
    }

    // HEAD: the roster and page are settled before the screen's widgets draw this frame.
    // HEAD：在本帧界面控件绘制之前确定名单与页码。
    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("HEAD"))
    private void sparkdlc$refreshNatsumeUi(DrawContext context, int mouseX, int mouseY, float delta,
                                           CallbackInfo ci) {
        if (sparkdlc$natsumeUi != null) {
            sparkdlc$natsumeUi.refresh();
        }
    }
}
