package dev.caecorthus.sparkdlc.client.mixin.role.killer.natsume;

import dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeInventoryUi;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Attaches 夏目安安's hypnosis target list ({@link NatsumeInventoryUi}) to Wathe's in-round inventory, the same seam as
 * the Witch Maiden's {@code WitchMaidenInventoryScreenMixin}; the inventory's 技能 panel places it. Its raw-role gate
 * and the Witch Maiden's exclude each other, so at most one of them fills the panel's row. Display only.
 * 将夏目安安的催眠目标名单（{@link NatsumeInventoryUi}）挂到 Wathe 局内背包，接缝与巫女的
 * {@code WitchMaidenInventoryScreenMixin} 相同；由背包“技能”面板放置。它与巫女的真实职业门槛互斥，因此面板的职业行至多由其中
 * 一个填写。仅为显示。
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class NatsumeInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    protected NatsumeInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    // Keep Yarn: remapJar emits the intermediary form verifyUpstreamMixinSelectors checks. RETURN, not TAIL: Wathe's
    // init returns early when the shop is empty, and a TAIL hook then never ran. The panel exists by then (HEAD, 900).
    // 保持 Yarn：remapJar 生成 verifyUpstreamMixinSelectors 校验的 intermediary 形式。使用 RETURN 而非 TAIL：商店为空时
    // Wathe 的 init 会提前返回，TAIL 钩子因此不会执行。此时面板已创建（HEAD，order 900）。
    @Inject(method = "init()V", at = @At("RETURN"))
    private void sparkdlc$attachNatsumeUi(CallbackInfo ci) {
        NatsumeInventoryUi.attach((LimitedInventoryScreen) (Object) this, this::addDrawableChild);
    }
}
