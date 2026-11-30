package dev.caecorthus.sparkdlc.client.mixin.role.civilian.medium;

import dev.caecorthus.sparkdlc.client.role.civilian.medium.MediumHauntDrawer;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Attaches the Medium's role-owned 招魂 drawer to Wathe's inventory screen (owner 2026-11-13: 招魂 lives in the
 * inventory, never in the witch skill panel). The drawer is one widget added at the RETURN of init: every return,
 * because Wathe's init returns early when the player has no shop entries, and a TAIL hook then never ran (the drawer
 * was missing for a Medium without a shop). It takes the inventory's action zone; the 技能 panel re-checks its gate and
 * places it at the head of every frame, because a widget's own render is final and skipped while it is hidden.
 * 将通灵师自有的招魂抽屉挂到 Wathe 背包界面（所有者 2026-11-13：招魂位于背包页面，绝不进入魔女技能面板）。抽屉是在 init 的
 * RETURN 处加入的一个控件：覆盖每一处返回，因为玩家没有商店商品时 Wathe 的 init 会提前返回，原先的 TAIL 钩子因此从不执行
 * （没有商店的通灵师看不到抽屉）。它占据背包的技能区域；“技能”面板在每帧开头重新检查其门槛并放置它，因为控件自身的 render
 * 为 final，且隐藏时不会被调用。
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class MediumHauntInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Unique
    private MediumHauntDrawer sparkdlc$hauntDrawer;

    protected MediumHauntInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    // Keep Yarn: intermediary selectors crash runClient; remapJar emits the intermediary form verifyClientMixinSelectors checks.
    // 保持 Yarn：intermediary 选择器会使 runClient 崩溃；remapJar 生成的 intermediary 形式由 verifyClientMixinSelectors 校验。
    @Inject(method = "init()V", at = @At("RETURN"))
    private void sparkdlc$attachHauntDrawer(CallbackInfo ci) {
        sparkdlc$hauntDrawer = MediumHauntDrawer.attach((LimitedInventoryScreen) (Object) this,
                this::addDrawableChild);
    }
}
