package dev.caecorthus.sparkdlc.role.civilian.undercover;

import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverPlayerComponent;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Who counts as the Undercover, side-agnostic. Only the real role does: a Coroner wearing an Undercover disguise keeps
 * its own role and gets none of this (same rule as the blackout night vision).
 * 谁算卧底，与端无关。只有真实身份算：伪装成卧底的验尸官仍是验尸官，什么都拿不到（与熄灯夜视同一规则）。
 */
public final class UndercoverRoles {
    private UndercoverRoles() {
    }

    public static boolean isUndercover(@Nullable Role role) {
        return UndercoverRoleRules.isUndercover(role);
    }

    public static boolean isUndercover(@Nullable PlayerEntity player) {
        return player != null && isUndercover(SparkPlayers.roleOf(player));
    }

    /** The real Undercover in stage 2 (mask put on at least once this round). / 处于第二阶段的真卧底。 */
    public static boolean isStage2(@Nullable PlayerEntity player) {
        return isUndercover(player) && UndercoverPlayerComponent.KEY.get(player).isStage2();
    }

    /** Stage 2 and alive in a running round. / 第二阶段且在进行中的对局里存活。 */
    public static boolean isLivingStage2(@Nullable PlayerEntity player) {
        return isStage2(player) && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /**
     * Whether the CQCM mask and the tactical tomahawk work for this holder, on both sides
     * ({@link UndercoverRules#gearWorks}, owner 2026-11-30): anyone alive in a running round, and an Undercover only
     * from stage 2 on. Everything else of stage 2 stays the role's and keeps asking {@link #isLivingStage2}.
     * CQCM 面具与战术斧是否对该持有者生效，双端通用（{@link UndercoverRules#gearWorks}，负责人 2026-11-30）：任何在进行中的
     * 对局里存活的人，卧底则须进入第二阶段。第二阶段的其余内容仍属于该职业，继续使用 {@link #isLivingStage2}。
     */
    public static boolean mayUseGear(@Nullable PlayerEntity player) {
        return player != null && UndercoverRules.gearWorks(GameFunctions.isPlayerPlayingAndAlive(player),
                isUndercover(player), UndercoverPlayerComponent.KEY.get(player).isStage2());
    }
}
