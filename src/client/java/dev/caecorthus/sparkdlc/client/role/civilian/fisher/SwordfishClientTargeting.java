package dev.caecorthus.sparkdlc.client.role.civilian.fisher;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeTargetOcclusion;
import dev.caecorthus.sparkdlc.role.civilian.fisher.swordfish.SwordfishRules;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * Crosshair hint for a main-hand Swordfish, mirroring Wathe's knife hint (same 3-block {@code getKnifeTarget}, so a
 * nearer Seeker device and Wraith pass-through behave as for the knife). A player target additionally has to pass the
 * server's own reach check: Wathe's pick hits the bounding box's near face, while the stab is accepted by feet-to-feet
 * distance ({@code SwordfishRules.inReach} on {@code SwordfishStabService}), so without it the hint lit up about 0.3
 * blocks beyond the reach that lands. Presentation only: the server decides the stab.
 * 主手剑鱼的准星提示，与 Wathe 刀的提示一致（同样 3 格的 {@code getKnifeTarget}，更近的搜寻者设备与冤魂穿透与刀相同）。
 * 玩家目标还须通过服务端自己的距离判定：Wathe 的选靶命中碰撞箱的入射面，而刺击按脚到脚的中心距接受
 * （{@code SwordfishStabService} 上的 {@code SwordfishRules.inReach}），没有这一步时提示会在能刺中的距离之外约 0.3 格亮起。
 * 仅用于展示：是否刺中由服务端决定。
 */
public final class SwordfishClientTargeting {
    public static final Identifier TARGET_CROSSHAIR = Identifier.of("wathe", "hud/crosshair_target");
    public static final Identifier ATTACK_GLYPH = Identifier.of("wathe", "hud/knife_attack");

    private SwordfishClientTargeting() {
    }

    public static boolean showsTarget(ClientPlayerEntity player) {
        if (player == null || !player.getMainHandStack().isOf(SparkDlcItems.swordfish())) {
            return false;
        }
        // Hint only (the stab asks getKnifeTarget itself): a target hidden by BEAR smoke does not light it.
        // 仅提示（刺击自行调用 getKnifeTarget）：被 BEAR 烟雾挡住的目标不点亮准星。
        HitResult hit = SmokeTargetOcclusion.visibleHit(player, KnifeItem.getKnifeTarget(player));
        if (!(hit instanceof EntityHitResult entityHit)) {
            return false;
        }
        // Only players are narrowed; a stand-in (crow, device) answers to its own server range.
        // 只收窄玩家；替身（乌鸦、装置）按各自的服务端射程。
        return !(entityHit.getEntity() instanceof PlayerEntity target)
                || SwordfishRules.inReach(player.squaredDistanceTo(target));
    }
}
