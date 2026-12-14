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
import org.agmas.noellesroles.bomber.BomberPlayerComponent;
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
 * <p>The 20 s is the item's vanilla cooldown, with one exception kept here. NoellesRoles writes its own 3 s pass
 * cooldown over that same cooldown when a beeping bomb is passed to someone (it gates passing, not planting), which
 * would let a Bomber handed a bomb back plant again 3 s after passing it on. So a pass write never shortens the plant
 * cooldown: what it overwrote is held here ({@link #holdThroughPass}) while the receiver carries the bomb (a carrier
 * of a beeping bomb can only pass it), and shown again exactly as soon as a living carrier no longer has it
 * ({@link #restorePlantCooldown}: passed on, handed to a Partygoer, or gone off without killing them). Every other
 * cooldown write, a shortening included (Last Escape halving carried cooldowns, an admin clear), is the authority as
 * it is: every plant path reads the vanilla cooldown through {@link #plantCoolingDown}.
 * 这 20 秒就是物品的原版冷却，只有一个例外记在这里。滴滴响的炸弹传给别人时，NoellesRoles 会把自己的 3 秒传递冷却写进同一个
 * 原版冷却（它限制的是传递而不是放置），这会让被传回炸弹的炸弹客把炸弹传出去 3 秒后就能再放。因此传递写入从不缩短放置冷却：它
 * 覆盖掉的部分在接手者带着炸弹期间保存在这里（{@link #holdThroughPass}；带着滴滴响炸弹的人只能把它传出去），一旦活着的携带者
 * 不再带着它（传出去、交给派对客，或爆炸却没炸死他），就精确地重新显示出来（{@link #restorePlantCooldown}）。其他所有冷却写入，
 * 包括缩短（最后的逃脱把携带物品的冷却减半、管理员清除），都照原样生效：所有放置途径都经 {@link #plantCoolingDown} 读取原版冷却。</p>
 */
public final class TimedBombService {
    /**
     * Receiver UUID → server tick until which the plant cooldown a pass write covered runs.
     * 接手者 UUID → 被传递写入覆盖的放置冷却持续到的服务器刻。
     */
    private static final Map<UUID, Integer> HELD_THROUGH_PASS = new HashMap<>();
    private static boolean registered;

    private TimedBombService() {
    }

    /**
     * Forgets what a player holds when Wathe resets them (death, round start and end) and when an admin clears the
     * timed bomb's cooldown, and everything when the server stops.
     * Wathe 重置玩家（死亡、开局与结束）以及管理员清除定时炸弹冷却时忘掉该玩家保存的冷却；服务器停止时全部忘掉。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ResetPlayer.EVENT.register(player -> {
            if (!player.getWorld().isClient) {
                HELD_THROUGH_PASS.remove(player.getUuid());
            }
        });
        AdminCooldownClear.registerBeforeRemove((player, item) -> {
            if (item == ModItems.TIMED_BOMB) {
                HELD_THROUGH_PASS.remove(player.getUuid());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> HELD_THROUGH_PASS.clear());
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
        HELD_THROUGH_PASS.remove(user.getUuid());
        user.getItemCooldownManager().set(ModItems.TIMED_BOMB, BomberRules.TIMED_BOMB_USE_COOLDOWN_TICKS);
    }

    /**
     * A beeping bomb was just passed to {@code receiver}, whose timed bomb had {@code remainingBefore} ticks of
     * cooldown before NoellesRoles wrote its 3 s pass cooldown: the part the write cut off is held until the receiver
     * no longer carries the bomb.
     * 一颗滴滴响的炸弹刚传给 {@code receiver}；在 NoellesRoles 写入 3 秒传递冷却之前，其定时炸弹还剩 {@code remainingBefore}
     * 刻冷却：被这次写入截掉的部分保存到接手者不再带着炸弹为止。
     */
    public static void holdThroughPass(@Nullable PlayerEntity receiver, int remainingBefore) {
        if (receiver == null || receiver.getWorld().isClient || receiver.getServer() == null
                || remainingBefore <= ExactItemCooldowns.remainingTicks(receiver, ModItems.TIMED_BOMB)) {
            return;
        }
        HELD_THROUGH_PASS.merge(receiver.getUuid(), receiver.getServer().getTicks() + remainingBefore, Math::max);
    }

    /**
     * If {@code player} is alive and no longer carries a bomb, shows the plant cooldown a pass write covered again,
     * exactly, when it is longer than what the item shows now. Cheap when nothing is held; called on every tick of the
     * player's bomb component and right where a carrier gets rid of the bomb.
     * 若 {@code player} 活着且不再带着炸弹，而被传递写入覆盖的放置冷却比物品现在显示的更长，就把它精确地重新显示出来。没有保存
     * 任何冷却时开销很小；在玩家炸弹组件的每一刻以及携带者甩掉炸弹的地方调用。
     */
    public static void restorePlantCooldown(@Nullable PlayerEntity player) {
        if (player == null || player.getWorld().isClient || player.getServer() == null
                || !HELD_THROUGH_PASS.containsKey(player.getUuid())
                || BomberPlayerComponent.KEY.get(player).hasBomb() || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        int left = HELD_THROUGH_PASS.remove(player.getUuid()) - player.getServer().getTicks();
        if (left > 0 && player instanceof ServerPlayerEntity serverPlayer
                && ExactItemCooldowns.remainingTicks(serverPlayer, ModItems.TIMED_BOMB) < left) {
            ExactItemCooldowns.setPastModifiers(serverPlayer, ModItems.TIMED_BOMB, left);
        }
    }

    /**
     * Ticks before {@code player} may plant a timed bomb again (0 when free): the item's cooldown, or the part a pass
     * write covered while they still carry the bomb. Server only; 0 on the client.
     * {@code player} 还要多少刻才能再放定时炸弹（0 表示可以）：物品冷却，或在其仍带着炸弹期间被传递写入覆盖的部分。仅服务端；
     * 客户端为 0。
     */
    public static int plantTicksLeft(@Nullable PlayerEntity player) {
        if (player == null || player.getWorld().isClient || player.getServer() == null) {
            return 0;
        }
        restorePlantCooldown(player);
        int shown = ExactItemCooldowns.remainingTicks(player, ModItems.TIMED_BOMB);
        Integer heldUntil = HELD_THROUGH_PASS.get(player.getUuid());
        return heldUntil == null ? shown : Math.max(shown, heldUntil - player.getServer().getTicks());
    }

    /** Whether {@code player} may not plant a timed bomb yet. / {@code player} 是否还不能放定时炸弹。 */
    public static boolean plantCoolingDown(@Nullable PlayerEntity player) {
        return plantTicksLeft(player) > 0;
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
