package dev.caecorthus.sparkdlc.role.neutral.vulture.revolver;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Server side of the Standard Revolver ({@link StandardRevolverItem}): the rounds a shot spends and the round a
 * purchase loads. The gun never leaves its holder by itself (owner 2026-12-14: "秃鹫的制式左轮会掉。不应该掉的"): it is
 * not Wathe's revolver and registers no {@code ShouldDropOnDeath} listener, so a death leaves it, rounds included, in
 * the dead holder's inventory, and the innocent-shot punishment does not know it
 * ({@code mixin.role.neutral.vulture.GunShootPayloadStandardRevolverMixin}).
 * 制式左轮（{@link StandardRevolverItem}）的服务端：射击消耗的子弹与购买装填的子弹。这把枪不会自己离开持有者（所有者
 * 2026-12-14：“秃鹫的制式左轮会掉。不应该掉的”）：它不是 Wathe 的左轮，也不注册 {@code ShouldDropOnDeath} 监听器，因此死亡时它
 * 连同子弹留在死者的物品栏里；误伤好人的惩罚也不认它（{@code mixin.role.neutral.vulture.GunShootPayloadStandardRevolverMixin}）。
 */
public final class StandardRevolverService {
    private StandardRevolverService() {
    }

    /**
     * Whether Wathe's gun receiver must refuse a shot from {@code mainHand}: an empty Standard Revolver.
     * Wathe 的枪械接收器是否必须拒绝 {@code mainHand} 的射击：空的制式左轮。
     */
    public static boolean refusesShot(ItemStack mainHand) {
        return StandardRevolverItem.isStandardRevolver(mainHand)
                && !StandardRevolverRules.fires(StandardRevolverItem.rounds(mainHand));
    }

    /**
     * An accepted shot spends one round of the main-hand Standard Revolver; creative spends none, as Wathe spends no
     * derringer in creative.
     * 已接受的射击消耗主手制式左轮的一发子弹；创造模式不消耗，与 Wathe 在创造模式下不消耗德林加相同。
     */
    public static void spendRound(ServerPlayerEntity shooter) {
        ItemStack gun = shooter.getMainHandStack();
        if (!StandardRevolverItem.isStandardRevolver(gun) || shooter.isCreative()) {
            return;
        }
        StandardRevolverItem.setRounds(gun, StandardRevolverRules.afterShot(StandardRevolverItem.rounds(gun)));
    }

    /** What a round purchase did. / 一次子弹购买的结果。 */
    public enum LoadResult {
        LOADED,
        NO_GUN,
        FULL
    }

    /**
     * Loads one round into the buyer's Standard Revolver: the one in the main hand if it has room, else the first carried
     * one with room. {@link LoadResult#NO_GUN} without one, {@link LoadResult#FULL} when every one carried already holds
     * {@link StandardRevolverRules#MAX_ROUNDS}; nothing is loaded then.
     * 向买家的制式左轮装填一发：主手那把有空位就装它，否则装身上第一把有空位的。没有制式左轮时返回 {@link LoadResult#NO_GUN}，
     * 身上每把都已装满 {@link StandardRevolverRules#MAX_ROUNDS} 发时返回 {@link LoadResult#FULL}；这两种情况都不装填。
     */
    public static LoadResult loadRound(PlayerEntity player) {
        if (findGun(player) == null) {
            return LoadResult.NO_GUN;
        }
        ItemStack gun = findGunWithRoom(player);
        if (gun == null) {
            return LoadResult.FULL;
        }
        StandardRevolverItem.setRounds(gun, StandardRevolverRules.afterLoad(StandardRevolverItem.rounds(gun)));
        player.getInventory().markDirty();
        player.currentScreenHandler.sendContentUpdates();
        return LoadResult.LOADED;
    }

    private static @Nullable ItemStack findGunWithRoom(PlayerEntity player) {
        ItemStack mainHand = player.getMainHandStack();
        if (StandardRevolverItem.isStandardRevolver(mainHand)
                && StandardRevolverRules.canLoad(StandardRevolverItem.rounds(mainHand))) {
            return mainHand;
        }
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (StandardRevolverItem.isStandardRevolver(stack)
                    && StandardRevolverRules.canLoad(StandardRevolverItem.rounds(stack))) {
                return stack;
            }
        }
        return null;
    }

    /** Whether the player carries a Standard Revolver. / 玩家是否带着制式左轮。 */
    public static boolean carries(PlayerEntity player) {
        return findGun(player) != null;
    }

    private static @Nullable ItemStack findGun(PlayerEntity player) {
        ItemStack mainHand = player.getMainHandStack();
        if (StandardRevolverItem.isStandardRevolver(mainHand)) {
            return mainHand;
        }
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (StandardRevolverItem.isStandardRevolver(stack)) {
                return stack;
            }
        }
        return null;
    }
}
