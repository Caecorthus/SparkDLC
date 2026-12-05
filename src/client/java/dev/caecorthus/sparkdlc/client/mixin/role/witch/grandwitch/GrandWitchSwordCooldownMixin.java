package dev.caecorthus.sparkdlc.client.mixin.role.witch.grandwitch;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.role.witch.grandwitch.GrandWitchSwordHud;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.gui.CooldownRenderer;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the sword's slot badge (kill glyph and seconds plus five dash pips) above whichever hotbar or off-hand slot
 * holds it. Wathe's own number is cancelled only while the sword is held: it shows the dash timer alone, easily read as
 * the kill timer. Another selected item keeps Wathe's number.
 * 在持剑的物品栏格或副手格上方绘制剑槽标记（剑形与击杀秒数，加 5 个冲刺点）。仅在手持仪礼剑时取消 Wathe 自己的数字
 * （它只有冲刺计时，易被误读为击杀冷却）；选中其他物品时保留 Wathe 数字。
 *
 * <p>The badge belongs to the item, not to the Grand Witch (owner 2026-12-01): any living participant who holds a
 * sword gets it, whatever the role. Where the badge is not drawn (no round, a dead holder), Wathe's number stays, so
 * the dash timer is never left without any display.
 * 剑槽标记属于物品而非大魔女（所有者 2026-12-01）：任何持剑的存活参与者都会看到，与职业无关。不绘制标记时（没有对局、
 * 持有者已死亡）保留 Wathe 的数字，冲刺计时不会没有任何显示。</p>
 */
@Mixin(CooldownRenderer.class)
public abstract class GrandWitchSwordCooldownMixin {
    @Inject(method = "renderHud", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$drawSwordSlotBadge(TextRenderer renderer, ClientPlayerEntity player,
                                                     DrawContext context, RenderTickCounter tickCounter,
                                                     CallbackInfo ci) {
        if (!SparkDlcServerConnection.isConfirmedServer() || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        // Draws nothing unless a hotbar or off-hand slot holds the sword. / 物品栏格与副手格都没有剑时不绘制。
        GrandWitchSwordHud.renderSlotBadge(context, renderer, player, tickCounter.getTickDelta(true));
        if (player.getMainHandStack().isOf(SparkDlcItems.ceremonialSword())) {
            ci.cancel();
        }
    }
}
