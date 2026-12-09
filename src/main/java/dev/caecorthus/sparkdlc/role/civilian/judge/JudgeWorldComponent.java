package dev.caecorthus.sparkdlc.role.civilian.judge;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The complete round ledger is private; sync exposes only what everyone sees: who is revealed, and the condemned.
 * 完整回合账本仅存服务端，同步只包含所有人都看得到的内容：谁正被透视，以及死囚。 */
public final class JudgeWorldComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<JudgeWorldComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("judge_round"), JudgeWorldComponent.class);
    private static final int MAX_SAVED_PLAYERS = 16384;
    private final World world;
    private final JudgeRoundState state = new JudgeRoundState();
    private final JudgeSelectionSessions sessions = new JudgeSelectionSessions();
    private final Map<UUID, Long> visibleReveals = new HashMap<>();
    private final Set<UUID> visibleCondemned = new HashSet<>();
    private final Set<UUID> initializedJudges = new HashSet<>();
    private Set<UUID> previousViewers = Set.of();

    public JudgeWorldComponent(World world) {
        this.world = world;
    }

    JudgeRoundState state() {
        return state;
    }

    JudgeSelectionSessions sessions() {
        return sessions;
    }

    boolean initializeJudge(UUID player) {
        return initializedJudges.add(player);
    }

    /**
     * Server: whether the player is under a kill ban now (the attacker-side immunity of {@code JudgeKillAttribution}).
     * The ban is not synced, so a client always reads false.
     * 服务端：该玩家此刻是否处于禁杀中（{@code JudgeKillAttribution} 作用于攻击方的免疫）。禁杀不同步，客户端恒为 false。
     */
    public boolean isSentenced(UUID player) {
        return !world.isClient && roundActive(player) && state.isBanned(player, world.getTime());
    }

    /** Both sides: whether everyone sees the player through walls now (a timed reveal or a death sentence). / 双端：此刻是否全场透视该玩家（限时透视或死刑）。 */
    public boolean isRevealed(UUID player) {
        if (!roundActive(player)) {
            return false;
        }
        if (!world.isClient) {
            return state.isRevealed(player, world.getTime());
        }
        return visibleCondemned.contains(player) || visibleReveals.getOrDefault(player, 0L) > world.getTime();
    }

    /** Both sides: whether the player is condemned (死囚). / 双端：该玩家是否为死囚。 */
    public boolean isCondemned(UUID player) {
        if (!roundActive(player)) {
            return false;
        }
        return world.isClient ? visibleCondemned.contains(player) : state.isCondemned(player);
    }

    private boolean roundActive(UUID player) {
        return player != null
                && GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    public void sync() {
        if (!world.isClient) {
            KEY.sync(world);
        }
    }

    void clearRound() {
        state.clear();
        sessions.clear();
        visibleReveals.clear();
        visibleCondemned.clear();
        initializedJudges.clear();
        previousViewers = Set.of();
        sync();
    }

    @Override
    public void serverTick() {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        JudgeRuntime.tick(serverWorld, this);
        List<ServerPlayerEntity> players = serverWorld.getPlayers();
        if (viewersChanged(players)) {
            Set<UUID> viewers = new HashSet<>();
            for (ServerPlayerEntity player : players) {
                if (isViewer(player)) {
                    viewers.add(player.getUuid());
                }
            }
            previousViewers = Set.copyOf(viewers);
            sync();
        }
    }

    /**
     * Allocation-free set comparison: a world's players have distinct UUIDs (the entity manager refuses a duplicate),
     * so the viewers equal {@code previousViewers} exactly when each one is in it and the counts match.
     * 无分配的集合比较：同一世界的玩家 UUID 互不相同（实体管理器拒绝重复 UUID），因此当每名观察者都在
     * {@code previousViewers} 中且数量相等时，二者恰好相等。
     */
    private boolean viewersChanged(List<ServerPlayerEntity> players) {
        int viewers = 0;
        for (ServerPlayerEntity player : players) {
            if (isViewer(player)) {
                if (!previousViewers.contains(player.getUuid())) {
                    return true;
                }
                viewers++;
            }
        }
        return viewers != previousViewers.size();
    }

    private static boolean isViewer(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator() && !player.isCreative();
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient.getWorld() == world;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        boolean allowed = recipient.getWorld() == world
                && GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(recipient)
                && !recipient.isSpectator() && !recipient.isCreative();
        Map<UUID, Long> publicReveals = allowed ? state.reveals() : Map.of();
        Set<UUID> publicCondemned = allowed ? state.condemned() : Set.of();
        long now = world.getTime();
        Map<UUID, Long> current = new HashMap<>();
        publicReveals.forEach((player, expiry) -> {
            if (expiry > now) {
                current.put(player, expiry);
            }
        });
        buf.writeVarInt(current.size());
        current.forEach((player, expiry) -> {
            buf.writeUuid(player);
            buf.writeVarInt((int) Math.min(JudgeRules.MAX_TIMED_TICKS, expiry - now));
        });
        buf.writeVarInt(publicCondemned.size());
        for (UUID player : publicCondemned) {
            buf.writeUuid(player);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_SAVED_PLAYERS || count > buf.readableBytes() / 17) {
            throw new IllegalArgumentException("Invalid Judge sentence view");
        }
        Map<UUID, Long> incoming = new HashMap<>();
        for (int i = 0; i < count; i++) {
            UUID player = buf.readUuid();
            int remaining = buf.readVarInt();
            if (remaining < 0 || remaining > JudgeRules.MAX_TIMED_TICKS || incoming.containsKey(player)) {
                throw new IllegalArgumentException("Invalid Judge sentence duration");
            }
            incoming.put(player, world.getTime() + remaining);
        }
        int condemnedCount = buf.readVarInt();
        if (condemnedCount < 0 || condemnedCount > MAX_SAVED_PLAYERS || condemnedCount > buf.readableBytes() / 16) {
            throw new IllegalArgumentException("Invalid Judge condemned view");
        }
        Set<UUID> incomingCondemned = new HashSet<>();
        for (int i = 0; i < condemnedCount; i++) {
            if (!incomingCondemned.add(buf.readUuid())) {
                throw new IllegalArgumentException("Duplicate Judge condemned player");
            }
        }
        visibleReveals.clear();
        visibleReveals.putAll(incoming);
        visibleCondemned.clear();
        visibleCondemned.addAll(incomingCondemned);
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        tag.remove("OpeningParticipants");
        if (!state.active()) {
            tag.remove("Match");
            tag.remove("Players");
            return;
        }
        tag.putUuid("Match", state.match());
        NbtList players = new NbtList();
        Map<UUID, Integer> kills = state.kills();
        Map<UUID, Long> reveals = state.reveals();
        Map<UUID, Long> bans = state.bans();
        Set<UUID> condemned = state.condemned();
        for (UUID uuid : state.participants()) {
            NbtCompound player = new NbtCompound();
            player.putUuid("Player", uuid);
            player.putInt("Kills", kills.getOrDefault(uuid, 0));
            player.putLong("RevealExpiry", reveals.getOrDefault(uuid, 0L));
            player.putLong("BanExpiry", bans.getOrDefault(uuid, 0L));
            player.putBoolean("Condemned", condemned.contains(uuid));
            players.add(player);
        }
        tag.put("Players", players);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        state.clear();
        sessions.clear();
        visibleReveals.clear();
        visibleCondemned.clear();
        initializedJudges.clear();
        previousViewers = Set.of();
        if (world.isClient || !tag.containsUuid("Match")) {
            return;
        }
        NbtList entries = tag.getList("Players", NbtElement.COMPOUND_TYPE);
        if (entries.size() > MAX_SAVED_PLAYERS) {
            return;
        }
        Set<UUID> participants = new HashSet<>();
        Map<UUID, Integer> kills = new HashMap<>();
        Map<UUID, Long> reveals = new HashMap<>();
        Map<UUID, Long> bans = new HashMap<>();
        Set<UUID> condemned = new HashSet<>();
        for (NbtElement element : entries) {
            NbtCompound player = (NbtCompound) element;
            if (!player.containsUuid("Player")) {
                continue;
            }
            UUID uuid = player.getUuid("Player");
            participants.add(uuid);
            kills.put(uuid, Math.max(0, player.getInt("Kills")));
            if (player.contains("RevealExpiry") || player.contains("BanExpiry")) {
                reveals.put(uuid, Math.max(0L, player.getLong("RevealExpiry")));
                bans.put(uuid, Math.max(0L, player.getLong("BanExpiry")));
            } else {
                // A round saved before the 2026-12-07 rework: its single sentence (up to 60 s) was both the outline and
                // the kill ban; capped to the longest timed part now, which is all a client can be told.
                // 2026-12-07 重做之前保存的回合：其唯一的判决（最长 60 秒）同时是轮廓与禁杀；截到现在最长的限时刑罚，这也是
                // 客户端能被告知的上限。
                long legacy = Math.min(Math.max(0L, player.getLong("SentenceExpiry")),
                        world.getTime() + JudgeRules.MAX_TIMED_TICKS);
                reveals.put(uuid, legacy);
                bans.put(uuid, legacy);
            }
            if (player.getBoolean("Condemned")) {
                condemned.add(uuid);
            }
        }
        state.restore(tag.getUuid("Match"), participants, kills, reveals, bans, condemned);
    }
}
