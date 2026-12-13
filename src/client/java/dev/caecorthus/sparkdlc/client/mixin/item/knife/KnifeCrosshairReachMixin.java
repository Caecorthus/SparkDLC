package dev.caecorthus.sparkdlc.client.mixin.item.knife;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.doctor4t.wathe.client.gui.CrosshairRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * External Wathe seam: the knife crosshair lights only where the server would accept the stab. Wathe's hint asks
 * {@code KnifeItem.getKnifeTarget}, a 3-block ray from the eye that hits the target's bounding box on its near face;
 * the server (Wathe's {@code KnifeStabPayload} receiver and this mod's stance gate, {@code WatheKnife.REACH}) accepts
 * by {@code target.distanceTo(attacker)}, i.e. feet-to-feet centre distance. The box is 0.3 blocks half-wide, so the
 * hint lit up to ~0.3 blocks beyond the reach that lands, more across a height difference. The value is filtered where
 * the HUD consumes it, exactly like the smoke hint; {@code getKnifeTarget} itself is untouched, so what a stab sends
 * and what the server resolves stay as they were. Only targets that are players are narrowed: a stand-in the other
 * selectors substitute (drone, puppet, crow, device) answers to its own server range, not to the knife's.
 * 外部 Wathe 接缝：小刀准星只在服务端会接受刺击的距离上亮起。Wathe 的提示调用 {@code KnifeItem.getKnifeTarget}——
 * 从眼睛发出的 3 格射线，命中目标是碰撞箱的入射面；而服务端（Wathe 的 {@code KnifeStabPayload} 接收器与本模组的架势关口
 * {@code WatheKnife.REACH}）按 {@code target.distanceTo(attacker)}，即脚到脚的中心距接受。碰撞箱半宽 0.3 格，因此提示会在
 * 能刺中的距离之外约 0.3 格亮起，有高度差时更多。该值在 HUD 使用处过滤，与烟雾提示完全一样；{@code getKnifeTarget}
 * 本身不改动，所以刺击发送的内容与服务端的判定保持原样。只收窄玩家目标：其他选靶替换出的替身（无人机、皮套、乌鸦、装置）
 * 有各自的服务端射程，不按小刀的射程算。
 */
@Mixin(CrosshairRenderer.class)
public abstract class KnifeCrosshairReachMixin {
    @ModifyExpressionValue(
            method = "renderCrosshair",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/item/KnifeItem;getKnifeTarget(Lnet/minecraft/entity/player/PlayerEntity;)Lnet/minecraft/util/hit/HitResult;"
            )
    )
    private static HitResult sparkdlc$knifeHintMatchesServerReach(
            HitResult hit,
            MinecraftClient client,
            ClientPlayerEntity player,
            DrawContext context,
            RenderTickCounter tickCounter
    ) {
        // The cross sword rides this branch with its own duel-only hint (CrossSwordWatheCrosshairMixin); a bystander
        // Wathe's pick happens to hit must not switch that hint off. / 十字剑以自己的仅限决斗的提示走这一分支
        // （CrossSwordWatheCrosshairMixin）；Wathe 选靶碰巧命中的旁人不能把它关掉。
        if (player.getMainHandStack().isOf(SparkDlcItems.crossSword())) {
            return hit;
        }
        if (hit instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof PlayerEntity target
                && target.distanceTo(player) > WatheKnife.REACH) {
            return null;
        }
        return hit;
    }
}
