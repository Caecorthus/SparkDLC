package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/**
 * The Barbarian cannot pick guns up from the ground (owner 2026-12-09, StarRailExpress {@code canPickUpRevolver} false):
 * a dropped {@code wathe:guns} item stays on the floor when a Barbarian walks over it. Only the ground pickup is
 * refused (the Xia Ke's seam, {@code ItemEntity#onPlayerCollision} HEAD, asked by
 * {@code mixin.role.civilian.barbarian.BarbarianGunPickupMixin}); a gun that reaches a Barbarian any other way is an
 * item like any other and works for its holder. The role is read live and exactly, so a former Barbarian is free
 * again. Server authority only; a creative player is exempt, as in Wathe's own pickup guard.
 * 野人不能从地上捡枪（所有者 2026-12-09，StarRailExpress {@code canPickUpRevolver} 为 false）：野人走过掉落的 {@code wathe:guns}
 * 物品时不会捡起。只拒绝地面拾取（与侠客相同的接缝，{@code ItemEntity#onPlayerCollision} HEAD，由
 * {@code mixin.role.civilian.barbarian.BarbarianGunPickupMixin} 询问）；以其他途径到野人手里的枪与任何物品一样，对持有者照常生效。
 * 职业按实时精确判定，因此职业已改变的前野人恢复自由。只由服务端裁定；创造模式玩家豁免，与 Wathe 自身的拾取拦截一致。
 */
public final class BarbarianGunRules {
    private BarbarianGunRules() {
    }

    /** Ground pickup veto from live state. / 依据实时状态的地面拾取否决。 */
    public static boolean blocksPickup(@Nullable PlayerEntity player, @Nullable ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty() || player.getWorld() == null) {
            return false;
        }
        return blocks(!player.getWorld().isClient, player.isCreative(), stack.isIn(WatheItemTags.GUNS),
                () -> BarbarianRules.isBarbarian(GameWorldComponent.KEY.get(player.getWorld()).getRole(player)));
    }

    /**
     * Pure veto: server side, not creative, a gun, and the player's live role is exactly the Barbarian (asked last).
     * 纯否决：服务端、非创造模式、是枪械，且玩家的实时职业恰为野人（最后才询问）。
     */
    static boolean blocks(boolean serverSide, boolean creative, boolean gun, BooleanSupplier barbarian) {
        return serverSide && !creative && gun && barbarian.getAsBoolean();
    }
}
