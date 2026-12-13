/*
 * Derived from StarRailExpress DecreeService (blocksTeleport, blocksRevival, the ALLOW_REVIVE and disguise listeners)
 * at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The questions the three "entry" decrees ask: 禁止传送 ({@link Decree#TELEPORT}), 禁止变身 ({@link Decree#MORPH}) and
 * 禁止复活 ({@link Decree#REVIVAL}). There is no hub: every feature that teleports a player on request, starts a new
 * look, or brings a dead player back asks here at its own entry point, BEFORE it spends coins, mana, a charge, an item
 * or its cooldown. The {@code blocks…} methods only answer; the {@code refuse…} methods also tell the actor on the
 * action bar ({@link Decrees#notifyBlocked}). None of them reads a role: a decree restricts by where a player stands.
 * 三条“入口”律令的判定：禁止传送、禁止变身与禁止复活。没有集中的枢纽：每个应请求传送玩家、开始新外观或让死者归来的功能，都在自己的
 * 入口处、在花费金币、魔力、次数、物品或冷却之前来这里询问。{@code blocks…} 只回答；{@code refuse…} 还会在动作栏告知行动者
 * （{@link Decrees#notifyBlocked}）。它们都不读取职业：律令只按玩家所处的位置限制。
 *
 * <ul>
 *     <li>TELEPORT: refused when the one who asks for it or anyone it would move is bound. Lifecycle moves (revival
 *     placement, rewinds, feign anchors, position locks, death-savers, moment shuffles, releases) never ask.</li>
 *     <li>MORPH: returning to oneself is always allowed. DecreeEffects also ends a Morphling's running disguise.</li>
 *     <li>REVIVAL: refused when the reviver is bound or the place the dead would stand up at (their corpse) lies in a
 *     domain. A dead player is never bound, so the place is asked by position. Asked at the request and again when the
 *     dead player's answer arrives, since a domain may have opened or ended in the 15 s between.</li>
 * </ul>
 * TELEPORT：请求者或任何会被移动的人受约束时拒绝。生命周期类的移动（复活落位、回溯、假死锚点、位置锁定、免死、时刻洗牌、释放）从不询问。
 * MORPH：始终允许变回自己。DecreeEffects 还会解除变形者的现有伪装。REVIVAL：复活者受约束，或死者将要站起的位置（其尸体）位于领域内
 * 时拒绝。死者从不受约束，因此按位置询问。在发起请求时询问一次，在死者答复到达时再问一次，因为这 15 秒内领域可能出现或结束。
 */
public final class DecreeEntryGates {
    private DecreeEntryGates() {
    }

    // ---- 禁止传送 / TELEPORT ----

    /** Both sides: whether any of these players is bound by 禁止传送. / 两端通用：这些玩家中是否有人受“禁止传送”约束。 */
    public static boolean blocksTeleportOf(@Nullable PlayerEntity... players) {
        if (players == null) {
            return false;
        }
        for (PlayerEntity player : players) {
            if (Decrees.isRestricted(player, Decree.TELEPORT)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Server: {@link #blocksTeleportOf} over the actor and everyone the teleport would move; a refusal tells the actor.
     * 服务端：对行动者与所有会被传送移动的人做 {@link #blocksTeleportOf}；拒绝时告知行动者。
     */
    public static boolean refuseTeleport(ServerPlayerEntity actor, @Nullable PlayerEntity... moved) {
        if (!Decrees.isRestricted(actor, Decree.TELEPORT) && !blocksTeleportOf(moved)) {
            return false;
        }
        Decrees.notifyBlocked(actor);
        return true;
    }

    // ---- 禁止变身 / MORPH ----

    /** Both sides: whether this player may not start a new look now. / 两端通用：该玩家此刻是否不能开始新的外观。 */
    public static boolean blocksMorph(@Nullable PlayerEntity player) {
        return Decrees.isRestricted(player, Decree.MORPH);
    }

    /** Server: {@link #blocksMorph}; a refusal tells the player. / 服务端：{@link #blocksMorph}；拒绝时告知该玩家。 */
    public static boolean refuseMorph(ServerPlayerEntity player) {
        if (!blocksMorph(player)) {
            return false;
        }
        Decrees.notifyBlocked(player);
        return true;
    }

    // ---- 禁止复活 / REVIVAL ----

    /**
     * Server: whether a revival is forbidden now. {@code reviver} is the living player doing it (null for a revival
     * nobody performs by hand); {@code place} is where the dead would stand up, normally their corpse.
     * 服务端：此刻是否禁止这次复活。{@code reviver} 是实施复活的存活玩家（无人亲手实施的复活传 null）；{@code place} 是死者将要站起
     * 的位置，通常是其尸体。
     */
    public static boolean blocksRevival(@Nullable PlayerEntity reviver, @Nullable World world, @Nullable Vec3d place) {
        return Decrees.isRestricted(reviver, Decree.REVIVAL)
                || DecreeDomainService.isRestrictedAt(world, place, Decree.REVIVAL);
    }

    /** Server: {@link #blocksRevival}; a refusal tells the reviver. / 服务端：{@link #blocksRevival}；拒绝时告知复活者。 */
    public static boolean refuseRevival(ServerPlayerEntity reviver, @Nullable World world, @Nullable Vec3d place) {
        if (!blocksRevival(reviver, world, place)) {
            return false;
        }
        Decrees.notifyBlocked(reviver);
        return true;
    }
}
