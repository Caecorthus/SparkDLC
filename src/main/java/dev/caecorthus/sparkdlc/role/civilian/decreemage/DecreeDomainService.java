/*
 * Derived from StarRailExpress DecreeService (Domain, cast, tick, isRestrictedAt, clear) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The server's authority over decree domains (律令领域).
 *
 * <p><b>A domain</b> is a sphere of {@link Decree#RADIUS} blocks (edge included, same world) around its caster that
 * moves with the caster. One per mage: a new decree by the same mage replaces the old domain; domains of different
 * mages overlap freely. It runs until its end tick, and ends early as soon as its caster is no longer a living,
 * playing Decree Mage of an ACTIVE round, on the caster's disconnect, on any role assignment or Wathe reset of the
 * caster, and at the round's end.</p>
 *
 * <p><b>Binding.</b> At the end of every world tick, and at once when a decree is issued, each player of that world
 * gets the list of the domains they stand in written to their {@link DecreeBoundComponent} (synced to the owner, and
 * only when the list changed): entering binds, leaving frees, nothing lingers. Only living participants of the round
 * are bound, the caster included; a spectator or a dead player is in no domain. Every restriction, on both sides, then
 * reads {@link Decrees#isRestricted}; nothing reads a status effect. {@link DecreeEffects} keeps the marker and the
 * leased effects in step with the same list.</p>
 *
 * <p>Server thread only. The table is cleared when the server stops.</p>
 *
 * 服务端对律令领域的权威管理。
 *
 * <p><b>领域</b>是以施法者为球心、半径 {@link Decree#RADIUS} 格（含边界，同一世界）并随施法者移动的球体。每位法师一个：同一法师的新
 * 律令取代旧领域；不同法师的领域可以任意重叠。它持续到结束刻；一旦施法者不再是 ACTIVE 回合中存活的律令法师、施法者断线、施法者被
 * 分配任何身份或被 Wathe 重置、或回合结束，便提前结束。</p>
 *
 * <p><b>约束。</b>每个世界刻末，以及颁布律令的当刻，该世界每名玩家所处的领域列表都会写入其 {@link DecreeBoundComponent}（同步给本人，
 * 且仅在列表变化时）：进入即受约束，离开即解除，不留残余。只有对局中存活的参与者会被约束，施法者也在内；旁观者与死者不在任何领域内。
 * 此后两端的所有限制都读取 {@link Decrees#isRestricted}；没有任何东西读取状态效果。{@link DecreeEffects} 按同一列表维护标记与短租
 * 效果。</p>
 *
 * <p>仅服务端线程。服务器停止时清空。</p>
 */
public final class DecreeDomainService {
    private record Live(ServerPlayerEntity caster, DecreeDomain domain) {
    }

    /** Caster → domain, in cast order. / 施法者 → 领域，按施放顺序。 */
    private static final Map<UUID, Live> DOMAINS = new LinkedHashMap<>();
    /** Players whose component or effects still hold something of a domain. / 组件或效果中仍留有领域内容的玩家。 */
    private static final Set<UUID> BOUND = new HashSet<>();
    private static boolean registered;

    private DecreeDomainService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Common initializer, so both sides know the type; only the server ever sends it.
        // 在通用初始化器中注册，两端都知道该类型；只有服务端发送。
        PayloadTypeRegistry.playS2C().register(DecreeImpactS2CPayload.ID, DecreeImpactS2CPayload.CODEC);
        ServerTickEvents.END_WORLD_TICK.register(DecreeDomainService::tick);
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                end(serverPlayer.getUuid());
            }
        });
        ResetPlayer.EVENT.register(player -> {
            end(player.getUuid());
            release(player);
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                clear(serverWorld);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayerEntity player = handler.player;
            end(player.getUuid());
            // Before the player is saved: the leased effects go, what they covered comes back.
            // 在玩家存盘之前：移除短租效果，恢复被其覆盖的效果。
            release(player);
            DecreeEffects.forget(player.getUuid());
            Decrees.forgetNotice(player.getUuid());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            DOMAINS.clear();
            BOUND.clear();
            DecreeEffects.forgetAll();
            Decrees.forgetNotices();
        });
    }

    /**
     * Server only: the caster issues {@code decree} now, for the decree's own duration. No gate is checked here
     * ({@code DecreeMageCastService} did); the binding starts in this very tick.
     * 仅服务端：施法者此刻颁布 {@code decree}，持续该律令自身的时长。此处不检查任何门槛（{@code DecreeMageCastService} 已检查）；
     * 约束在当刻即开始。
     */
    public static void cast(ServerPlayerEntity caster, Decree decree) {
        open(caster, decree, caster.getServerWorld().getTime() + decree.durationTicks());
    }

    /**
     * Server only: opens the caster's domain of {@code decree} until the absolute world tick {@code endTick},
     * replacing the caster's old domain, binds everyone inside at once and sends {@code sparkdlc:decree_impact} to
     * each of them.
     * 仅服务端：展开施法者的 {@code decree} 领域直到绝对世界刻 {@code endTick}，取代其旧领域，立即约束其中的所有人，并向他们各发送
     * 一次 {@code sparkdlc:decree_impact}。
     */
    public static void open(ServerPlayerEntity caster, Decree decree, long endTick) {
        UUID id = caster.getUuid();
        DecreeDomain domain = new DecreeDomain(id, decree, endTick);
        // Removed first, so the new domain is the last in cast order. / 先移除，使新领域排在施放顺序的最后。
        DOMAINS.remove(id);
        DOMAINS.put(id, new Live(caster, domain));
        ServerWorld world = caster.getServerWorld();
        refresh(world, world.getTime());
        DecreeImpactS2CPayload impact = new DecreeImpactS2CPayload(id, decree.id());
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (DecreeBoundComponent.KEY.get(player).domains().contains(domain)
                    && ServerPlayNetworking.canSend(player, DecreeImpactS2CPayload.ID)) {
                ServerPlayNetworking.send(player, impact);
            }
        }
    }

    /** Server only: ends that caster's domain, if any; the bound players are freed at the end of this tick. / 仅服务端：结束该施法者的领域（如有）；被约束的玩家在本刻末解除。 */
    public static void end(UUID casterId) {
        DOMAINS.remove(casterId);
    }

    /** Server only: every running domain, in cast order. / 仅服务端：所有进行中的领域，按施放顺序。 */
    public static List<DecreeDomain> activeDomains() {
        List<DecreeDomain> domains = new ArrayList<>(DOMAINS.size());
        for (Live live : DOMAINS.values()) {
            domains.add(live.domain());
        }
        return List.copyOf(domains);
    }

    /** Server only: that caster's running domain, or null. / 仅服务端：该施法者进行中的领域；没有则为 null。 */
    public static @Nullable DecreeDomain domainOf(UUID casterId) {
        Live live = DOMAINS.get(casterId);
        return live == null ? null : live.domain();
    }

    /**
     * Server only (false on a client): whether {@code pos} lies inside a running domain of that decree in that world.
     * For things that are no living player, such as a corpse under 禁止复活; no caster is spared here.
     * 仅服务端（客户端恒为 false）：{@code pos} 是否位于该世界中一个仍在进行的该律令领域内。用于不是存活玩家的对象，例如“禁止复活”下的
     * 尸体；此处不豁免任何施法者。
     */
    public static boolean isRestrictedAt(@Nullable World world, @Nullable Vec3d pos, Decree decree) {
        if (!(world instanceof ServerWorld) || pos == null || DOMAINS.isEmpty()) {
            return false;
        }
        long now = world.getTime();
        for (Live live : DOMAINS.values()) {
            if (live.domain().decree() == decree && live.caster().getWorld() == world && active(live, now)
                    && Decree.inRange(live.caster().getPos().squaredDistanceTo(pos))) {
                return true;
            }
        }
        return false;
    }

    /**
     * End of a world tick: drops the domains of this world that ended, then rewrites every player's list.
     * 世界刻末：移除本世界中已结束的领域，然后重写每名玩家的列表。
     */
    public static void tick(ServerWorld world) {
        if (DOMAINS.isEmpty() && BOUND.isEmpty()) {
            return;
        }
        long now = world.getTime();
        DOMAINS.values().removeIf(live -> live.caster().getWorld() == world && !active(live, now));
        refresh(world, now);
    }

    private static boolean active(Live live, long now) {
        ServerPlayerEntity caster = live.caster();
        MinecraftServer server = caster.getServer();
        if (!live.domain().runsAt(now) || caster.isRemoved() || server == null
                || server.getPlayerManager().getPlayer(caster.getUuid()) != caster) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(caster.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && DecreeMageRules.isDecreeMage(game.getRole(caster)) && bindable(caster);
    }

    /** Only a living participant is ever in a domain. / 只有存活的参与者才会处于领域之中。 */
    private static boolean bindable(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator();
    }

    private static void refresh(ServerWorld world, long now) {
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            List<DecreeDomain> around = List.of();
            if (!DOMAINS.isEmpty() && bindable(player)) {
                for (Live live : DOMAINS.values()) {
                    ServerPlayerEntity caster = live.caster();
                    if (caster.getWorld() != world
                            || !(caster == player || Decree.inRange(player.squaredDistanceTo(caster)))) {
                        continue;
                    }
                    if (around.isEmpty()) {
                        around = new ArrayList<>(2);
                    }
                    around.add(live.domain());
                }
            }
            UUID id = player.getUuid();
            if (around.isEmpty() && !BOUND.contains(id)) {
                continue;
            }
            DecreeBoundComponent.KEY.get(player).setDomains(around);
            DecreeEffects.apply(player, around, now);
            // 禁止打开背包 closes a container that is open. / “禁止打开背包”关闭已打开的容器。
            DecreeHands.tickBound(player);
            if (around.isEmpty()) {
                BOUND.remove(id);
            } else {
                BOUND.add(id);
            }
        }
    }

    /** Takes everything of the domains off one player. / 移除一名玩家身上领域带来的一切。 */
    private static void release(ServerPlayerEntity player) {
        DecreeBoundComponent.KEY.get(player).setDomains(List.of());
        DecreeEffects.apply(player, List.of(), player.getServerWorld().getTime());
        BOUND.remove(player.getUuid());
    }

    /** The round's end: no domain of this world and nobody in it bound. / 回合结束：本世界不再有领域，其中无人受约束。 */
    private static void clear(ServerWorld world) {
        DOMAINS.values().removeIf(live -> live.caster().getWorld() == world);
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            release(player);
        }
    }
}
