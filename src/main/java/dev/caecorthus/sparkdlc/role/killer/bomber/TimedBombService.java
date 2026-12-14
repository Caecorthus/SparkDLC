package dev.caecorthus.sparkdlc.role.killer.bomber;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.ModItems;
import org.jetbrains.annotations.Nullable;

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
 */
public final class TimedBombService {
    private TimedBombService() {
    }

    /**
     * {@code user} just used a timed bomb (planted it on a player or a Partygoer, or hid it in a tray or bed): the item
     * cools down {@link BomberRules#TIMED_BOMB_USE_COOLDOWN_TICKS}. An ordinary item-cooldown write, so the holder's
     * cooldown effects apply to it as to any other item.
     * {@code user} 刚使用了定时炸弹（放到玩家或派对客身上，或藏进托盘或床里）：该物品冷却
     * {@link BomberRules#TIMED_BOMB_USE_COOLDOWN_TICKS}。普通的物品冷却写入，因此持有者身上的冷却效果与对其他物品一样生效。
     */
    public static void afterUse(@Nullable PlayerEntity user) {
        if (user == null || user.getWorld().isClient) {
            return;
        }
        user.getItemCooldownManager().set(ModItems.TIMED_BOMB, BomberRules.TIMED_BOMB_USE_COOLDOWN_TICKS);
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
