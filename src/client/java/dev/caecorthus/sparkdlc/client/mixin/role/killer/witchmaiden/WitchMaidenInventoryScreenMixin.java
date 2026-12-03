package dev.caecorthus.sparkdlc.client.mixin.role.killer.witchmaiden;

import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.WitchMaidenInventoryUi;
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
 * Attaches the role-owned avatar row to Wathe's existing inventory screen; the inventory's 技能 panel places it and
 * shows its empty state. / 将角色自有头像栏挂到 Wathe 现有背包；由背包“技能”面板放置并显示其空状态。
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class WitchMaidenInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Unique
    private WitchMaidenInventoryUi sparkdlc$witchMaidenUi;

    protected WitchMaidenInventoryScreenMixin(
            PlayerScreenHandler handler,
            PlayerInventory inventory,
            Text title
    ) {
        super(handler, inventory, title);
    }

    // Keep Yarn: intermediary selectors crash runClient; remapJar emits the intermediary form verifyClientMixinSelectors checks.
    // 保持 Yarn：intermediary 选择器会使 runClient 崩溃；remapJar 生成的 intermediary 形式由 verifyClientMixinSelectors 校验。
    // RETURN, not TAIL: Wathe's init returns early when the shop is empty, and a TAIL hook then never ran.
    // 使用 RETURN 而非 TAIL：商店为空时 Wathe 的 init 会提前返回，TAIL 钩子因此不会执行。
    @Inject(method = "init()V", at = @At("RETURN"))
    private void sparkdlc$attachWitchMaidenUi(CallbackInfo ci) {
        sparkdlc$witchMaidenUi = WitchMaidenInventoryUi.attach(
                (LimitedInventoryScreen) (Object) this,
                this::addDrawableChild
        );
    }
}
