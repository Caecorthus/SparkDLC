package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The two roles that always carry 立场坚定 (owner rule 2026-12-13): the Charon and every Lost Soul. The role → trait
 * rule covers the Charon at round start like every other role-required trait; a Lost Soul is only written mid-round,
 * after the round's trait planning has already run, so it is granted here whenever a soul rises. Both follow the same
 * switch: with 立场坚定 disabled in the world's trait settings neither gets it.
 * 固定自带立场坚定的两个身份（所有者规则 2026-12-13）：卡戎与每一个迷失的灵魂。职业 → 词条规则和其他职业必带词条一样在开局
 * 覆盖卡戎；迷失的灵魂只在对局中途写入，那时本局的天赋规划早已跑完，因此在灵魂起身时在这里补上。两者遵循同一个开关：世界词条
 * 设置中禁用立场坚定时两者都不获得。
 */
public final class FerrymanTraits {
    private FerrymanTraits() {
    }

    /** Whether this role is a Lost Soul. / 该职业是否为迷失的灵魂。 */
    public static boolean isLostSoul(@Nullable Role role) {
        return role != null && SparkDlcRoles.LOST_SOUL_ID.equals(role.identifier());
    }

    /**
     * Makes sure a rising soul holds 立场坚定, keeping every trait they already have and outside the three-slot cap: the
     * trait is fixed for the role, not one of its draws. Nothing happens when the trait is disabled for the world.
     * 确保起身的灵魂持有立场坚定，保留他已有的全部词条，且不占三槽上限：该身份固定自带它，而不是抽到它。世界中禁用该词条时
     * 不做任何事。
     */
    public static void ensureStandsFirm(@Nullable ServerPlayerEntity player) {
        if (player == null || !SparkTraitsApi.isTraitEnabled(player.getWorld(), TraitIds.STANDS_FIRM)) {
            return;
        }
        SparkTraitsApi.grantActiveTraitForRuntime(player, TraitIds.STANDS_FIRM);
    }
}
