package dev.caecorthus.sparkdlc.client.sabotage;

import dev.caecorthus.sparkdlc.faction.witch.WitchFactionRoles;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerOwnerComponent;
import dev.caecorthus.sparkdlc.entity.PartygoerEntity;
import dev.caecorthus.sparkdlc.sabotage.net.SyncBlackoutSightS2CPacket;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopRules;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerVisibilityRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.session.RiftSessionService;
import dev.caecorthus.sparkdlc.sabotage.BlackoutSightRules;
import dev.caecorthus.sparkdlc.role.witch.WitchInstinctPolicy;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * Client side of {@link BlackoutSightRules}. For a player the instinct key may not reveal, the highlight is evaluated
 * as if the key were released: every key-gated answer (Wathe's killer path, the traits, faction policies, other
 * listeners) drops out, while outlines that show without the key survive untouched. Releasing the key, rather than
 * returning -1, is what keeps ability outlines alive; the same trick the USEC cloak uses.
 * BlackoutSightRules 的客户端部分。对本能键不能透视的玩家，按“未按本能键”重新计算描边：所有需要按键的结果（Wathe 杀手
 * 路径、词条、阵营策略、其他监听器）都会消失，而不用按键就显示的描边原样保留。之所以模拟松开按键而不是直接
 * 返回 -1，正是为了保留技能描边；USEC 隐匿用的也是这种做法。
 *
 * <p>Asked from several threads at once: the outline check runs on the client thread and on others (Entity Culling's
 * CullThread, T-0017). The key-released state is therefore per thread ({@link BlackoutKeyRelease}), the synced state
 * is written by the client thread alone and read as it is, and the viewer's team, cached per world tick since
 * outlines are asked for every entity every frame, is one immutable value swapped in whole.
 * 会同时被多个线程询问：描边判定既在客户端线程上运行，也在其他线程上运行（Entity Culling 的 CullThread，T-0017）。因此“按键视为松开”
 * 的状态按线程保存（{@link BlackoutKeyRelease}）；同步来的状态只由客户端线程写入、其他线程照原样读取；观察者的阵营按世界 tick 缓存
 * （每帧每个实体都要查询描边），缓存是一个整体替换的不可变值。</p>
 */
public final class BlackoutSightClient {
    private static volatile boolean blackout;
    private static volatile boolean lineSight;
    private static volatile Set<UUID> linkedPartners = Set.of();

    /**
     * The viewer's facts for one world tick. Immutable and replaced in whole, so a thread never reads one tick's
     * key with another tick's answer.
     * 观察者在一个世界 tick 内的事实。不可变且整体替换，因此任何线程都不会读到“这一 tick 的键配上另一 tick 的结果”。
     */
    private record ViewerFacts(World world, long tick, UUID viewer, boolean exempt, BlackoutSightRules.Team team) {
        boolean covers(World world, long tick, UUID viewer) {
            return this.world == world && this.tick == tick && this.viewer.equals(viewer);
        }
    }

    private static volatile @Nullable ViewerFacts cachedFacts;

    private BlackoutSightClient() {
    }

    public static void apply(SyncBlackoutSightS2CPacket packet) {
        blackout = packet.active();
        lineSight = packet.lineSight();
        linkedPartners = Set.copyOf(packet.linkedPartners());
    }

    /**
     * Whether the server last reported a blackout over this world (a Wathe blackout, which the lights sabotage also
     * is). Task navigation reads it to hide its compass, silhouettes and trail the frame the blackout starts, before
     * the server's PAUSED snapshot arrives.
     * 服务端最近一次同步是否报告本世界处于停电（Wathe 停电，灯光破坏也属于它）。任务导航读取它，在停电开始的同一帧、
     * 早于服务端 PAUSED 快照到达时隐藏方位条、剪影与粒子路线。
     */
    public static boolean isBlackoutActive() {
        return blackout;
    }

    public static void reset() {
        blackout = false;
        lineSight = false;
        linkedPartners = Set.of();
        cachedFacts = null;
    }

    /** Whether the server granted blackout line vision to this client. / 服务端是否给予本客户端熄灯线条视野。 */
    public static boolean lineSightGranted() {
        return lineSight;
    }

    /** Whether {@code key} must read as released right now. / 此刻 key 是否必须视为未按下。 */
    public static boolean releasesKey(KeyBinding key) {
        return key == WatheClient.instinctKeybind && BlackoutKeyRelease.open();
    }

    /** Whether Wathe's instinct gates must read false right now. / 此刻 Wathe 的本能入口是否必须返回 false。 */
    public static boolean releasesKey() {
        return BlackoutKeyRelease.open();
    }

    public static int highlight(Entity target, IntSupplier original) {
        if (BlackoutKeyRelease.open() || !restricts(target)) {
            return original.getAsInt();
        }
        return BlackoutKeyRelease.evaluate(original);
    }

    private static boolean restricts(Entity target) {
        if (blackout && target instanceof PartygoerEntity partygoer) {
            return restrictsPartygoer(partygoer);
        }
        if (!blackout || !(target instanceof PlayerEntity targetPlayer)) {
            return false;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || viewer.getUuid().equals(targetPlayer.getUuid())) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(viewer.getWorld());
        ViewerFacts facts = viewerFacts(viewer, game);
        if (facts.exempt()) {
            return false;
        }
        BlackoutSightRules.Team targetTeam = switch (facts.team()) {
            // Only these teams compare roles; skip the faction lookup for the rest.
            // 只有这两个阵营需要比较身份；其余阵营跳过阵营查询。
            case WITCH, CORRUPT_COP -> targetTeam(WitchInstinctPolicy.roleForInstinct(targetPlayer, game));
            case KILLER, ALONE -> BlackoutSightRules.Team.ALONE;
        };
        return !BlackoutSightRules.keyMayReveal(true, false, facts.team(), targetTeam,
                linkedPartners.contains(targetPlayer.getUuid()));
    }

    /**
     * A Partygoer counts as its owner ({@link PartygoerVisibilityRules#blackoutMayReveal}). Its owner only reaches
     * killer and spectator clients; elsewhere it reads null, which changes nothing: other teams never see a killer's
     * Partygoer in the dark and spectators are exempt.
     * 派对客按其召唤者处理（见 PartygoerVisibilityRules#blackoutMayReveal）。召唤者只会同步到杀手与旁观者客户端；其他客户端读到
     * null，这不影响结果：其他阵营在黑暗中本就看不到杀手的派对客，旁观者则不受限制。
     */
    private static boolean restrictsPartygoer(PartygoerEntity partygoer) {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null) {
            return false;
        }
        ViewerFacts facts = viewerFacts(viewer, GameWorldComponent.KEY.get(viewer.getWorld()));
        UUID owner = PartygoerOwnerComponent.ownerOf(partygoer);
        return !PartygoerVisibilityRules.blackoutMayReveal(true, facts.exempt(), facts.team(),
                viewer.getUuid().equals(owner), owner != null && linkedPartners.contains(owner));
    }

    private static ViewerFacts viewerFacts(ClientPlayerEntity viewer, GameWorldComponent game) {
        World world = viewer.getWorld();
        long tick = world.getTime();
        UUID viewerId = viewer.getUuid();
        ViewerFacts cached = cachedFacts;
        if (cached != null && cached.covers(world, tick, viewerId)) {
            return cached;
        }
        // A Rift Gate occupant is a living spectator who keeps instinct, so it stays bound by the blackout like
        // everyone outside a gate; otherwise a witch in a gate saw every player through walls in the dark.
        // 裂隙门内玩家是保留本能的存活旁观者，因此与门外一样受熄灯限制；否则门内的魔女在黑暗中能隔墙看到所有玩家。
        Role role = WitchInstinctPolicy.roleForInstinct(viewer, game);
        // The Lone Walker is immune to blackouts and keeps its instinct in the dark (owner 2026-12-11). Its instinct
        // shows every living player in one colour, so what is outlined names no team.
        // 孤行者免疫停电，在黑暗中保留本能（所有者 2026-12-11）。它的本能把每名存活玩家都画成同一种颜色，描边不会暴露任何阵营。
        boolean exempt = !GameFunctions.isPlayerPlayingAndAlive(viewer)
                || GameFunctions.isPlayerSpectatingOrCreative(viewer) && !RiftSessionService.isInside(viewer)
                || SparkRoleApi.isWraithActive(viewer)
                || LoneWalkerRules.isLoneWalker(role);
        BlackoutSightRules.Team team = BlackoutSightRules.team(
                SparkTraitsApi.isEffectiveKiller(role, viewer),
                CorruptCopRules.isCorruptCop(role) || CorruptCopRules.isCorruptCopTeammate(role),
                WitchFactionRoles.isWitchFactionRole(role));
        ViewerFacts facts = new ViewerFacts(world, tick, viewerId, exempt, team);
        cachedFacts = facts;
        return facts;
    }

    private static BlackoutSightRules.Team targetTeam(@Nullable Role role) {
        return BlackoutSightRules.team(
                role != null && role.canUseKiller(),
                CorruptCopRules.isCorruptCop(role) || CorruptCopRules.isCorruptCopTeammate(role),
                WitchFactionRoles.isWitchFactionRole(role));
    }
}
