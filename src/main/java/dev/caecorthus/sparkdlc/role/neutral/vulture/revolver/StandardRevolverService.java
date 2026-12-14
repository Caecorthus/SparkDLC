package dev.caecorthus.sparkdlc.role.neutral.vulture.revolver;

import dev.doctor4t.wathe.api.event.ShouldDropOnDeath;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Server side of the Standard Revolver ({@link StandardRevolverItem}): the rounds a shot spends, the round a purchase
 * loads, and the death drop. Wathe drops its revolver on every death ({@code GameFunctions.shouldDropOnDeath} answers
 * {@code true} for it before asking {@link ShouldDropOnDeath}), so the Standard Revolver drops too, with the rounds
 * still in it; whoever picks it up can fire them.
 * 制式左轮（{@link StandardRevolverItem}）的服务端：射击消耗的子弹、购买装填的子弹，以及死亡掉落。Wathe 的左轮在每次死亡时都会
 * 掉落（{@code GameFunctions.shouldDropOnDeath} 在询问 {@link ShouldDropOnDeath} 之前就对它答复 {@code true}），因此制式左轮
 * 同样掉落，其中的子弹仍在；捡到的人可以把它们打出去。
 */
public final class StandardRevolverService {
    private static boolean registered;

    private StandardRevolverService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ShouldDropOnDeath.EVENT.register((stack, victim) -> StandardRevolverItem.isStandardRevolver(stack));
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

    /**
     * Loads one round into the buyer's Standard Revolver: the one in the main hand, else the first one carried. False
     * (nothing loaded) without one.
     * 向买家的制式左轮装填一发：主手那把，否则身上第一把。没有时返回 false（不装填）。
     */
    public static boolean loadRound(PlayerEntity player) {
        ItemStack gun = findGun(player);
        if (gun == null) {
            return false;
        }
        StandardRevolverItem.setRounds(gun, StandardRevolverRules.afterLoad(StandardRevolverItem.rounds(gun)));
        player.getInventory().markDirty();
        player.currentScreenHandler.sendContentUpdates();
        return true;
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
