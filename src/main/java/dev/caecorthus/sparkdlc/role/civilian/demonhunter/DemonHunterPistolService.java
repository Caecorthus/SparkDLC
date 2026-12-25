package dev.caecorthus.sparkdlc.role.civilian.demonhunter;

import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.demonhunter.DemonHunterPistolItem;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Server side of the Demon Hunter pistol rework (rules in {@link DemonHunterPistolRules}): the pistol handed out with
 * the role, and the facts the mixins on NoellesRoles' pistol code ask for ({@code mixin.role.civilian.demonhunter}).
 * NoellesRoles still owns the item, the shot, the 2 bullets per frenzy start and the removal at the round reset.
 * 猎魔枪重做的服务端部分（规则见 {@link DemonHunterPistolRules}）：随职业发放的猎魔枪，以及挂在 NoellesRoles 猎魔枪代码上的
 * mixin（{@code mixin.role.civilian.demonhunter}）所询问的事实。物品、射击、每次疯魔开始的 2 发子弹以及回合重置时的移除仍归
 * NoellesRoles。
 */
public final class DemonHunterPistolService {
    /**
     * The player whose ground gun pickup is being decided right now, else null: written by the server thread
     * around {@code ItemEntity#onPlayerCollision}, compared by identity (a client-side player object never matches).
     * 此刻正在判定地面捡枪的玩家，否则为 null：由服务端线程在 {@code ItemEntity#onPlayerCollision} 前后写入，按对象身份比较
     * （客户端的玩家对象永远不会相等）。
     */
    private static @Nullable PlayerEntity gunPickupBy;

    private DemonHunterPistolService() {
    }

    /**
     * {@code RoleAssigned}, at the round start and mid-round alike (Wathe clears the inventory before any round-start
     * assignment, so the pistol is not wiped): a new Demon Hunter gets an empty pistol unless one is already carried.
     * A frenzy that is already running adds no bullets. Reassignment never takes a pistol back.
     * {@code RoleAssigned}，开局与对局中途相同（Wathe 在开局赋职前清空背包）：没有枪的猎魔人拿到一把空枪。
     * 已经在进行的疯魔不会补发子弹，转职也不收枪。
     */
    public static void assignForRole(ServerPlayerEntity player, @Nullable Role role) {
        if (DemonHunterPistolRules.keepsPistol(role)) {
            issuePistol(player);
        }
    }

    /**
     * Whether the player keeps the pistol all round: the raw role, as NoellesRoles' frenzy listeners read it
     * ({@code getAllWithRole}); a disguise is not a Demon Hunter.
     * 该玩家是否整局保留猎魔枪：按原始职业判断，与 NoellesRoles 疯魔监听器的读取方式一致（{@code getAllWithRole}）；
     * 伪装不算猎魔人。
     */
    public static boolean keepsPistol(PlayerEntity player) {
        return DemonHunterPistolRules.keepsPistol(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /** Psycho ticks left, of any psycho kind. / 还有疯魔 tick（任何一种疯魔）。 */
    public static boolean isFrenzied(PlayerEntity player) {
        return PlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0;
    }

    /**
     * The one definition of "someone is frenzied": a living player of the round with psycho ticks left. Wathe's
     * {@code isPsychoActive} counts the public psycho only, so the Jester Moment, the Pig God chase, the Depression
     * counterattack and the Silencer's silent psycho would be missed.
     * “有人处于疯魔”的唯一定义：本局一名存活玩家还有疯魔 tick。Wathe 的 {@code isPsychoActive} 只统计公开疯魔，会漏掉小丑时刻、
     * 皮革追杀、抑郁反击与静语者的静默疯魔。
     */
    public static boolean isAnyoneFrenzied(ServerWorld world) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (isFrenzied(player) && GameFunctions.isPlayerPlayingAndAlive(player)) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@link #isAnyoneFrenzied} at a frenzy start; the player whose frenzy starts always counts.
     * 疯魔开始时的 {@link #isAnyoneFrenzied}；开启疯魔的玩家本人一定算在内。
     */
    public static boolean isAnyoneFrenziedWith(ServerPlayerEntity frenziedPlayer) {
        return isFrenzied(frenziedPlayer) || isAnyoneFrenzied(frenziedPlayer.getServerWorld());
    }

    /**
     * The pistol's last bullet was fired and the stack stays: NoellesRoles removes the stack without writing the
     * count, so the count is written here.
     * 猎魔枪打出了最后一发而物品堆保留：NoellesRoles 直接移除物品堆、不写回数量，因此在这里写回。
     */
    public static void emptyPistol(ItemStack pistol) {
        pistol.set(ModItems.BULLETS, 0);
    }

    /**
     * One bullet back into the pistol that just fired (still in the main hand: the shot is only accepted from
     * there, and {@link DemonHunterPistolRules#keepsEmptiedPistol} kept it).
     * 把一发子弹还给刚开过火的猎魔枪（仍在主手：只有主手的枪才能开火，且 {@link DemonHunterPistolRules#keepsEmptiedPistol}
     * 保住了它）。
     */
    public static void refundBullet(ServerPlayerEntity shooter) {
        ItemStack pistol = shooter.getMainHandStack();
        if (pistol.isOf(ModItems.DEMON_HUNTER_PISTOL)) {
            pistol.set(ModItems.BULLETS, pistol.getOrDefault(ModItems.BULLETS, 0) + 1);
        }
    }

    /**
     * Never exempt a second Demon Hunter pistol. Close a successful pickup window with {@link #endGunPickup}.
     * 捡第二把猎魔枪时不豁免。成功打开窗口后必须用 {@link #endGunPickup} 关闭。
     */
    public static boolean beginGunPickup(PlayerEntity player, ItemStack groundStack) {
        // The tag test goes first: every item a player touches comes through here. / 先判标签：玩家碰到的每个掉落物都会经过这里。
        if (player.getWorld().isClient || !groundStack.isIn(WatheItemTags.GUNS)
                || groundStack.isOf(ModItems.DEMON_HUNTER_PISTOL)) {
            return false;
        }
        gunPickupBy = player;
        return true;
    }

    /** Closes the window of {@link #beginGunPickup}. / 关闭 {@link #beginGunPickup} 打开的窗口。 */
    public static void endGunPickup() {
        gunPickupBy = null;
    }

    /**
     * Filter each pistol separately: one empty pistol must not hide another loaded gun from Wathe's inventory scan.
     * 逐把判定猎魔枪，避免一把空枪让 Wathe 的背包检查漏掉其他有弹的枪。
     */
    public static Predicate<ItemStack> heldGunTest(PlayerEntity owner, Predicate<ItemStack> test) {
        if (owner == null || owner != gunPickupBy) {
            return test;
        }
        return stack -> {
            if (stack.isOf(ModItems.DEMON_HUNTER_PISTOL)
                    && DemonHunterPistolRules.ignoresPistolForPickup(keepsPistol(owner),
                            stack.getOrDefault(ModItems.BULLETS, 0))) {
                return false;
            }
            return test.test(stack);
        };
    }

    /**
     * Wathe's client-side gun-drop punishment never drops the pistol, regardless of ammunition.
     * Wathe 的客户端丢枪惩罚从不丢弃猎魔枪，与弹量无关。
     */
    public static Predicate<ItemStack> exceptPistol(Predicate<ItemStack> test) {
        return stack -> !stack.isOf(ModItems.DEMON_HUNTER_PISTOL) && test.test(stack);
    }

    private static void issuePistol(ServerPlayerEntity player) {
        if (DemonHunterPistolItem.findPistol(player) != null
                || player.currentScreenHandler.getCursorStack().isOf(ModItems.DEMON_HUNTER_PISTOL)) {
            return;
        }
        ItemStack pistol = new ItemStack(ModItems.DEMON_HUNTER_PISTOL);
        pistol.set(ModItems.BULLETS, DemonHunterPistolRules.ISSUED_BULLETS);
        // NoellesRoles' own way of handing the pistol out (first free hotbar slot). With no free slot nothing is
        // given, and NoellesRoles' frenzy-start branch for a hunter without a pistol applies.
        // 与 NoellesRoles 自己发枪的方式相同（第一个空的快捷栏格）。没有空格时不发，届时由 NoellesRoles 在疯魔开始时对无枪
        // 猎魔人的分支处理。
        ShopEntry.insertStackInFreeSlot(player, pistol);
    }
}
