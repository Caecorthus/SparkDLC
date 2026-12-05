package dev.caecorthus.sparkdlc.client.mixin.role.witch.grandwitch;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.role.witch.grandwitch.GrandWitchSwordHud;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.gui.CrosshairRenderer;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the sword's own marks to Wathe's custom crosshair: attack recharge underneath, kill cooldown glyph on the left,
 * dash cooldown chevrons on the right. Hidden with the crosshair outside first person.
 * 在 Wathe 自定义准星上加入仪礼剑标记：下方攻击蓄力，左侧击杀冷却剑形，右侧冲刺冷却双箭头。非第一人称时随准星隐藏。
 *
 * <p>The marks belong to the item, not to the Grand Witch (owner 2026-12-01): any living participant with the sword
 * in the main hand gets them, whatever the role.
 * 这些标记属于物品而非大魔女（所有者 2026-12-01）：任何主手持剑的存活参与者都会看到，与职业无关。</p>
 */
@Mixin(CrosshairRenderer.class)
public abstract class GrandWitchSwordCrosshairMixin {
    @Inject(method = "renderCrosshair", at = @At("TAIL"))
    private static void sparkdlc$renderSwordCooldowns(MinecraftClient client, ClientPlayerEntity player,
                                                       DrawContext context, RenderTickCounter tickCounter,
                                                       CallbackInfo ci) {
        if (!SparkDlcServerConnection.isConfirmedServer()
                || client.options.hudHidden
                || !GameFunctions.isPlayerPlayingAndAlive(player)
                || !client.options.getPerspective().isFirstPerson()
                || !player.getMainHandStack().isOf(SparkDlcItems.ceremonialSword())) {
            return;
        }
        GrandWitchSwordHud.renderCrosshair(context, player, tickCounter.getTickDelta(true));
    }
}
