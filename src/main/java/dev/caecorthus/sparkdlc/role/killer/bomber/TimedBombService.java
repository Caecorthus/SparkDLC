package dev.caecorthus.sparkdlc.role.killer.bomber;

import dev.caecorthus.sparkdlc.cooldown.api.AdminCooldownClear;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Bomber's timed bomb after the 2026-12-14 sidegrade (炸弹客平调): the item's cooldown after each use and the
 * Bomber's coins when a bomb is attached. Server thread only.
 * 2026-12-14 平调（炸弹客平调）之后的炸弹客定时炸弹：每次使用后的物品冷却，以及炸弹被装到人身上时炸弹客得到的金币。仅限服务端线程。
 *
 * <p>The cooldown belongs to the item: whoever made the use gets it, whatever the role (owner 2026-12-01, a standalone
 * item is never bound to a role). Who may plant at all is still NoellesRoles' and the trap service's rule.
 * 冷却属于物品：谁使用就给谁，不问职业（所有者 2026-12-01，单独作为物品的东西永远不绑定角色）。谁能放置仍由 NoellesRoles
 * 与陷阱服务的规则决定。</p>
 *
 * <p>The 20 s is kept here as each holder's plant deadline, the authority every plant path asks
 * ({@link #plantCoolingDown}: a plant on a player, on a Partygoer, a tray or bed trap), and shown as the item's vanilla
 * cooldown. NoellesRoles writes its own 3 s pass cooldown over the same vanilla cooldown when a beeping bomb is passed
 * (it gates passing, not planting), so the vanilla cooldown alone could not hold the 20 s: a Bomber handed a bomb back
 * would plant again 3 s after passing it on. A received bomb never touches the deadline; once the holder has passed
 * the bomb on, the rest of the deadline is shown again ({@link #showPlantCooldown}).
 * 这 20 秒作为每个持有者的放置截止时刻保存在这里，所有放置途径都询问它（{@link #plantCoolingDown}：放到玩家身上、放到派对客身上、
 * 托盘或床陷阱），并显示为物品的原版冷却。传递滴滴响的炸弹时，NoellesRoles 会把自己的 3 秒传递冷却写进同一个原版冷却（它限制的
 * 是传递而不是放置），因此只靠原版冷却守不住这 20 秒：被传回炸弹的炸弹客把炸弹传出去 3 秒后就能再放。收到炸弹从不改动截止时刻；
 * 持有者把炸弹传出去之后，剩余的截止时间会重新显示出来（{@link #showPlantCooldown}）。</p>
 */
public final class TimedBombService {
    /** Holder UUID → server tick at which they may plant again. / 持有者 UUID → 可再次放置的服务器刻。 */
    private static final Map<UUID, Integer> PLANT_READY_AT = new HashMap<>();
    private static boolean registered;

    private TimedBombService() {
    }

    /**
     * Forgets a player's deadline when Wathe resets them (death, round start and end) and when an admin clears the
     * timed bomb's cooldown, and every deadline when the server stops.
     * Wathe 重置玩家（死亡、开局与结束）以及管理员清除定时炸弹冷却时忘掉该玩家的截止时刻；服务器停止时全部忘掉。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ResetPlayer.EVENT.register(player -> {
            if (!player.getWorld().isClient) {
                PLANT_READY_AT.remove(player.getUuid());
            }
        });
        AdminCooldownClear.registerBeforeRemove((player, item) -> {
            if (item == ModItems.TIMED_BOMB) {
                PLANT_READY_AT.remove(player.getUuid());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PLANT_READY_AT.clear());
    }

    /**
     * {@code user} just used a timed bomb (planted it on a player or a Partygoer, or hid it in a tray or bed): the item
     * cools down {@link BomberRules#TIMED_BOMB_USE_COOLDOWN_TICKS}. An ordinary item-cooldown write, so the holder's
     * cooldown effects apply to it as to any other item.
     * {@code user} 刚使用了定时炸弹（放到玩家或派对客身上，或藏进托盘或床里）：该物品冷却
     * {@link BomberRules#TIMED_BOMB_USE_COOLDOWN_TICKS}。普通的物品冷却写入，因此持有者身上的冷却效果与对其他物品一样生效。
     * The plant deadline is the length that write really got. / 放置截止时刻取这次写入实际得到的时长。
     */
    public static void afterUse(@Nullable PlayerEntity user) {
        if (user == null || user.getWorld().isClient || user.getServer() == null) {
            return;
        }
        user.getItemCooldownManager().set(ModItems.TIMED_BOMB, BomberRules.TIMED_BOMB_USE_COOLDOWN_TICKS);
        int ticks = ExactItemCooldowns.remainingTicks(user, ModItems.TIMED_BOMB);
        if (ticks > 0) {
            PLANT_READY_AT.put(user.getUuid(), user.getServer().getTicks() + ticks);
        } else {
            PLANT_READY_AT.remove(user.getUuid());
        }
    }

    /**
     * Ticks before {@code player} may plant a timed bomb again (0 when free), whatever the item's vanilla cooldown
     * says. Server only; 0 on the client. / {@code player} 还要多少刻才能再放定时炸弹（0 表示可以），不看物品的原版冷却。
     * 仅服务端；客户端为 0。
     */
    public static int plantTicksLeft(@Nullable PlayerEntity player) {
        if (player == null || player.getWorld().isClient || player.getServer() == null) {
            return 0;
        }
        Integer readyAt = PLANT_READY_AT.get(player.getUuid());
        if (readyAt == null) {
            return 0;
        }
        int left = readyAt - player.getServer().getTicks();
        if (left <= 0) {
            PLANT_READY_AT.remove(player.getUuid());
            return 0;
        }
        return left;
    }

    /** Whether {@code player}'s plant deadline is still running. / {@code player} 的放置截止时刻是否未到。 */
    public static boolean plantCoolingDown(@Nullable PlayerEntity player) {
        return plantTicksLeft(player) > 0;
    }

    /**
     * {@code player} just got rid of a beeping bomb (passed it on, or handed it to a Partygoer): NoellesRoles left
     * the item's vanilla cooldown at its 3 s pass value, or cleared it, so the rest of the plant deadline is shown
     * again, exactly, when it is longer.
     * {@code player} 刚甩掉一颗滴滴响的炸弹（传给别人或交给派对客）：NoellesRoles 把物品的原版冷却留在 3 秒的传递值，或清除了它，
     * 因此当放置截止时间更长时，把剩余部分精确地重新显示出来。
     */
    public static void showPlantCooldown(@Nullable PlayerEntity player) {
        int left = plantTicksLeft(player);
        if (left > 0 && player instanceof ServerPlayerEntity serverPlayer
                && ExactItemCooldowns.remainingTicks(serverPlayer, ModItems.TIMED_BOMB) < left) {
            ExactItemCooldowns.setPastModifiers(serverPlayer, ModItems.TIMED_BOMB, left);
        }
    }

    /**
     * A timed bomb owned by {@code ownerUuid} was just attached to {@code victim}: planted on them, or picked up from a
     * tray or bed trap. Called once per attachment (a pass of a beeping bomb is no attachment, and nothing calls this on
     * a sync), so each bomb pays at most once per victim it is put on. Pays {@link BomberRules#BOMB_ATTACHED_REWARD}
     * through the normal shop balance when {@link #paysAttachReward} says so.
     * {@code ownerUuid} 的定时炸弹刚被装到 {@code victim} 身上：直接放置，或从托盘、床陷阱里带上。每次安装只调用一次（传递滴滴响的
     * 炸弹不是安装，同步也不会调用它），因此一颗炸弹对每个被装上的人至多付一次。{@link #paysAttachReward} 认可时经普通商店余额
     * 支付 {@link BomberRules#BOMB_ATTACHED_REWARD}。
     */
    public static void onAttached(ServerPlayerEntity victim, @Nullable UUID ownerUuid) {
        if (ownerUuid == null || victim.getServer() == null) {
            return;
        }
        ServerPlayerEntity owner = victim.getServer().getPlayerManager().getPlayer(ownerUuid);
        if (paysAttachReward(owner, victim)) {
            PlayerShopComponent.KEY.get(owner).addToBalance(BomberRules.BOMB_ATTACHED_REWARD);
        }
    }

    /**
     * Whether attaching {@code owner}'s bomb to {@code victim} pays: the owner is online, alive and playing, is the real
     * Bomber (a bounty stays with the role; the Coroner's Bomber disguise is not paid, as NoellesRoles never paid it its
     * bomb bonus), is not the victim, and the victim's effective faction is not the owner's (a teammate caught by a trap
     * pays nothing).
     * 把 {@code owner} 的炸弹装到 {@code victim} 身上是否付钱：主人在线、存活且在局；是真正的炸弹客（赏金留给职业；验尸官的炸弹客
     * 伪装不付，NoellesRoles 也从未付给它炸弹奖励）；不是受害者本人；受害者的有效阵营与主人不同（被陷阱炸到的队友不付钱）。
     */
    public static boolean paysAttachReward(@Nullable ServerPlayerEntity owner, ServerPlayerEntity victim) {
        if (owner == null || owner == victim || !GameFunctions.isPlayerPlayingAndAlive(owner)
                || !DroneService.isRealBomber(owner)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(owner.getWorld());
        return !SparkFactionApi.resolveEffectiveFaction(owner, game)
                .equals(SparkFactionApi.resolveEffectiveFaction(victim, game));
    }
}
