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
     * Whether the CQCM mask and the tactical tomahawk work for this holder, on both sides: anyone alive in a running
     * round. Neither the role nor the Undercover's stage is read (owner 2026-12-02: a stage-1 Undercover who holds a
     * tomahawk uses it like everyone else; until then it needed stage 2). Stage 2 itself and what it brings stay the
     * role's and keep asking {@link #isLivingStage2}.
     * CQCM 面具与战术斧是否对该持有者生效，双端通用：任何在进行中的对局里存活的人。不读取身份，也不读取卧底的阶段
     * （负责人 2026-12-02：持有战术斧的一阶段卧底与其他人一样能用；此前须进入第二阶段）。第二阶段本身及其带来的一切仍属于该职业，
     * 继续使用 {@link #isLivingStage2}。
     */
    public static boolean mayUseGear(@Nullable PlayerEntity player) {
        return player != null && GameFunctions.isPlayerPlayingAndAlive(player);
    }
}
