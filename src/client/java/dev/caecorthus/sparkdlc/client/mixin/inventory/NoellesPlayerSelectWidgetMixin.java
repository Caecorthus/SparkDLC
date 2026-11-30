package dev.caecorthus.sparkdlc.client.mixin.inventory;

import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.text.Text;
import org.agmas.noellesroles.client.SwapperPlayerWidget;
import org.agmas.noellesroles.client.widget.PlayerSelectWidget;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * NoellesRoles' player heads (Morphling, Swapper, Voodoo: {@code PlayerSelectWidget}) in the look of the 技能 panel.
 * NoellesRoles draws a vanilla button, a 30x30 {@code shop_slot} frame, a role-coloured highlight, a white name above
 * the head, a "Selected" tooltip and red seconds; this replaces that one {@code renderWidget} with the shared paint
 * ({@link InventoryWidgetPaint}): an {@link ExpressUi#wideWell}, the face, {@link ExpressUi#selected} for the
 * Voodoo's current target and the Swapper's first pick, a {@link ExpressUi#veil} with the seconds for the cooldown,
 * {@link ExpressUi#hover}, and the name in the brass tooltip at the mouse. A Morphling head of a dead player (drawn by
 * NoellesRoles in the WEAPON frame) keeps that mark as a {@link ExpressUi#CATEGORY_WEAPON} corner tab. NoellesRoles'
 * state accessors are read as they are; its click handler, cooldown check, candidate list and packets are untouched.
 * Pinned to the NoellesRoles jar in {@code gradle/verify/upstream-selectors.gradle}.
 * NoellesRoles 的玩家头像（变形者、交换者、巫毒师：{@code PlayerSelectWidget}）改用“技能”面板的外观。NoellesRoles 画的是原版按钮、
 * 30x30 的 {@code shop_slot} 框、职业色高亮、头像上方的白色名字、“Selected”提示框与红色秒数；这里把那一个 {@code renderWidget}
 * 换成共用绘制（{@link InventoryWidgetPaint}）：{@link ExpressUi#wideWell}、头像、巫毒师当前目标与交换者第一次选择用
 * {@link ExpressUi#selected}、冷却用带秒数的 {@link ExpressUi#veil}、{@link ExpressUi#hover}，名字显示在鼠标处的黄铜提示框中。
 * 变形者列表中已死亡玩家的头像（NoellesRoles 以 WEAPON 框绘制）保留这一标记，改为 {@link ExpressUi#CATEGORY_WEAPON} 角标。
 * NoellesRoles 的状态访问方法照原样读取；其点击处理、冷却判断、候选列表与数据包均不改动。由
 * {@code gradle/verify/upstream-selectors.gradle} 锁定到 NoellesRoles jar。
 */
@Mixin(PlayerSelectWidget.class)
public abstract class NoellesPlayerSelectWidgetMixin extends ButtonWidget {
    @Shadow
    @Final
    protected UUID targetUUID;

    protected NoellesPlayerSelectWidgetMixin(int x, int y, int width, int height, Text message, PressAction onPress,
                                             NarrationSupplier narrationSupplier) {
        super(x, y, width, height, message, onPress, narrationSupplier);
    }

    @Shadow
    protected abstract SkinTextures getSkinTextures();

    @Shadow
    protected abstract ShopEntry.Type getBackgroundType();

    @Shadow
    protected abstract boolean isOnCooldown();

    @Shadow
    protected abstract int getCooldownTicks();

    @Shadow
    protected abstract Text getHoverTooltip();

    // Keep Yarn: renderWidget overrides ClickableWidget's; remapJar rewrites the selector to its intermediary name.
    // 保持 Yarn：renderWidget 覆写 ClickableWidget 的方法，remapJar 会把选择器改写为 intermediary 名称。
    @Inject(method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$expressPlayerHead(DrawContext context, int mouseX, int mouseY, float delta,
                                            CallbackInfo ci) {
        ci.cancel();
        int x = getX();
        int y = getY();
        InventoryWidgetPaint.well(context, x, y);
        SkinTextures skin = getSkinTextures();
        if (skin != null) {
            PlayerSkinDrawer.draw(context, skin.texture(), x, y, 16);
        }
        // After the face: the full-bleed 16 px face would otherwise cover the tab's corner.
        // 在头像之后绘制：否则铺满的 16 像素头像会盖住角标。
        if (getBackgroundType() == ShopEntry.Type.WEAPON) {
            ExpressUi.categoryTab(context, x - InventoryWidgetPaint.FACE_INSET, y - InventoryWidgetPaint.FACE_INSET,
                    ExpressUi.CATEGORY_WEAPON);
        }
        boolean firstPick = (Object) this instanceof SwapperPlayerWidget
                && targetUUID.equals(SwapperPlayerWidget.playerChoiceOne);
        boolean cooling = isOnCooldown();
        InventoryWidgetPaint.states(context, x, y, isHovered(), isSelected() || firstPick, cooling,
                cooling ? getCooldownTicks() : 0);
        if (isHovered()) {
            InventoryWidgetPaint.tooltip(getHoverTooltip());
        }
    }
}
