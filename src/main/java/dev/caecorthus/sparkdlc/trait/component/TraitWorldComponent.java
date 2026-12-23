package dev.caecorthus.sparkdlc.trait.component;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.selection.TraitSlotRollChance;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static dev.caecorthus.sparkdlc.trait.component.TraitIdCodec.fromNbt;
import static dev.caecorthus.sparkdlc.trait.component.TraitIdCodec.readIdentifierSet;
import static dev.caecorthus.sparkdlc.trait.component.TraitIdCodec.toNbt;
import static dev.caecorthus.sparkdlc.trait.component.TraitIdCodec.writeIdentifierSet;

/**
 * Stores world-level trait state.
 * 保存世界级天赋状态：长期禁用列表、每局唯一占用、死亡时快照。
 */
public class TraitWorldComponent implements AutoSyncedComponent {
    public static final ComponentKey<TraitWorldComponent> KEY = ComponentRegistry.getOrCreate(SparkDLC.id("trait_world"), TraitWorldComponent.class);

    private final World world;
    private final dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeRoundState lastEscape =
            new dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeRoundState();
    private final Map<UUID, Long> lastEscapeClientDeadlines = new HashMap<>();
    private UUID lastEscapeGrayscaleOwner;

    public dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeRoundState lastEscape() {
        return lastEscape;
    }

    public boolean isLastEscapeActive(UUID player) {
        if (world.isClient) {
            // Read through get(): getOrDefault would box Long.MIN_VALUE on every per-frame invisibility check.
            // 使用 get() 读取：getOrDefault 会在每帧的隐身判定中反复装箱 Long.MIN_VALUE。
            Long deadline = lastEscapeClientDeadlines.get(player);
            return deadline != null && world.getTime() < deadline;
        }
        return lastEscape.isActive(player, world.getTime());
    }

    public boolean hasLastEscapeGrayscale(UUID player) {
        return world.isClient ? player.equals(lastEscapeGrayscaleOwner) : lastEscape.hasGrayscale(player);
    }
    private final LinkedHashSet<Identifier> disabledTraits = new LinkedHashSet<>();
    private final LinkedHashSet<Identifier> usedUniqueTraits = new LinkedHashSet<>();
    // Server-side round snapshot used when round-end data is built after a player leaves.
    // 服务端本局天赋快照，用于玩家离线后仍能正确生成回合结束数据。
    private final Map<UUID, List<Identifier>> roundTraitSnapshots = new HashMap<>();
    private final Map<UUID, List<Identifier>> deathTraitSnapshots = new HashMap<>();
    // Round-scoped Last Stand trigger memory survives player-level resets.
    // 本局背水一战触发记录会保留到回合清理，不随玩家级 reset 丢失。
    private final LinkedHashSet<UUID> lastStandTriggeredPlayers = new LinkedHashSet<>();
    private final LinkedHashSet<UUID> finalMomentLooseEnds = new LinkedHashSet<>();
    private float traitSlotRollChance = TraitSlotRollChance.DEFAULT;
    // Round-scoped final moment flag used by client highlight overlays.
    // 本局终局时刻标记，供客户端高亮覆盖使用。
    private boolean finalMomentActive;
    // Server-only per-tick memo of KillerTraitService's Oppressive scan; never saved or synced.
    // 仅服务端使用的压迫感扫描每 tick 缓存；不保存也不同步。
    private long oppressiveScanTime = Long.MIN_VALUE;
    private int oppressiveScanServerTick = Integer.MIN_VALUE;
    private boolean oppressiveScanActive;

    public TraitWorldComponent(World world) {
        this.world = world;
    }

    /**
     * Returns the Oppressive scan result remembered for this tick, or null when it must be recomputed. Both clocks key
     * it: world time stops under /tick freeze while players keep ticking, and the server tick alone misses time skips.
     * 返回本 tick 记住的压迫感扫描结果，需重算时返回 null。两种时钟共同作为键：/tick freeze 时世界时间停止而玩家仍在 tick，
     * 只用服务器 tick 又会漏掉时间跳变。
     */
    public Boolean oppressiveActiveAt(long time, int serverTick) {
        return time == oppressiveScanTime && serverTick == oppressiveScanServerTick ? oppressiveScanActive : null;
    }

    public void rememberOppressiveActive(long time, int serverTick, boolean active) {
        oppressiveScanTime = time;
        oppressiveScanServerTick = serverTick;
        oppressiveScanActive = active;
    }

    /** Map overrides apply to this copy, not the lobby. / 地图覆盖项只改这份副本，不改大厅。 */
    public static NbtCompound selectionSnapshot(ServerWorld world) {
        NbtCompound settings = new NbtCompound();
        KEY.get(world).writeToNbt(settings, world.getRegistryManager());
        return settings;
    }

    /** Loading also clears Last Escape and Final Moment. / 载入时也会清空绝处逢生与终局时刻的状态。 */
    public static void initializeArenaSelection(ServerWorld arena, NbtCompound settings) {
        KEY.get(arena).readFromNbt(settings, arena.getRegistryManager());
    }

    /** Live edits preserve round state and sync only on change. / 实时编辑保留本局状态，开关有变化才触发同步。 */
    public static void applyLiveSelectionChanges(ServerWorld world, Map<Identifier, Boolean> changes) {
        TraitWorldComponent component = KEY.get(world);
        changes.forEach((id, enabled) -> {
            if (component.isTraitEnabled(id) != enabled) {
                component.setTraitEnabled(id, enabled);
            }
        });
    }

    public boolean isTraitEnabled(Identifier traitId) {
        return !disabledTraits.contains(traitId);
    }

    public void setTraitEnabled(Identifier traitId, boolean enabled) {
        if (RetiredTraitIds.isRetired(traitId)) {
            if (disabledTraits.remove(traitId)) {
                sync();
            }
            return;
        }
        if (enabled) {
            disabledTraits.remove(traitId);
        } else {
            disabledTraits.add(traitId);
        }
        sync();
    }

    public float getTraitSlotRollChance() {
        return traitSlotRollChance;
    }

    public void setTraitSlotRollChance(float traitSlotRollChance) {
        float normalized = TraitSlotRollChance.normalize(traitSlotRollChance);
        if (Float.compare(this.traitSlotRollChance, normalized) != 0) {
            this.traitSlotRollChance = normalized;
            sync();
        }
    }

    public boolean isUniqueTraitUsed(Identifier traitId) {
        return usedUniqueTraits.contains(traitId);
    }

    public void markUniqueTraitUsed(Identifier traitId) {
        if (RetiredTraitIds.isRetired(traitId)) {
            return;
        }
        usedUniqueTraits.add(traitId);
        sync();
    }

    public void clearRoundState() {
        lastEscape.clear();
        lastEscapeClientDeadlines.clear();
        lastEscapeGrayscaleOwner = null;
        usedUniqueTraits.clear();
        roundTraitSnapshots.clear();
        deathTraitSnapshots.clear();
        lastStandTriggeredPlayers.clear();
        finalMomentLooseEnds.clear();
        finalMomentActive = false;
        sync();
    }

    /**
     * Runs a trait plan that is made ahead of its round (the self-select opening) as if no unique trait had been
     * handed out yet, then puts the last round's record back. Nothing else of the round state is touched and nothing
     * is synced, so a plan whose round never starts leaves this component as it found it.
     * 在本局开始之前制定词条方案（自选开局）时，视作尚未发出任何唯一词条，随后把上一局的记录放回原处。本局状态的其余部分不受影响，
     * 也不发生同步，因此对局最终没有开始的方案不会在本组件上留下任何痕迹。
     */
    public <T> T planningAhead(java.util.function.Supplier<T> plan) {
        List<Identifier> usedBefore = new ArrayList<>(usedUniqueTraits);
        usedUniqueTraits.clear();
        try {
            return plan.get();
        } finally {
            usedUniqueTraits.clear();
            usedUniqueTraits.addAll(usedBefore);
        }
    }

    public void markLastStandTriggered(UUID playerUuid) {
        if (playerUuid != null) {
            lastStandTriggeredPlayers.add(playerUuid);
        }
    }

    /** Restore one player's ledgers without resetting other players or the round's unique trait draws.
     * 仅还原一人的背水和词条记录，保留其他玩家和本局唯一词条的分配记录。 */
    public void restoreLastStand(UUID uuid, boolean triggered, List<Identifier> roundTraits, List<Identifier> deathTraits) {
        if (triggered) lastStandTriggeredPlayers.add(uuid);
        else lastStandTriggeredPlayers.remove(uuid);
        if (roundTraits.isEmpty()) roundTraitSnapshots.remove(uuid);
        else roundTraitSnapshots.put(uuid, roundTraits);
        if (deathTraits.isEmpty()) deathTraitSnapshots.remove(uuid);
        else deathTraitSnapshots.put(uuid, deathTraits);
        sync();
    }

    public boolean hasLastStandTriggered(UUID playerUuid) {
        return playerUuid != null && lastStandTriggeredPlayers.contains(playerUuid);
    }

    public boolean hasAnyLastStandTriggered() {
        return !lastStandTriggeredPlayers.isEmpty();
    }

    public boolean isFinalMomentActive() {
        return finalMomentActive;
    }

    public void setFinalMomentActive(boolean finalMomentActive) {
        if (this.finalMomentActive != finalMomentActive) {
            this.finalMomentActive = finalMomentActive;
            if (!finalMomentActive) finalMomentLooseEnds.clear();
            sync();
        }
    }

    public void markFinalMomentLooseEnd(UUID playerUuid) {
        if (playerUuid != null && finalMomentLooseEnds.add(playerUuid)) {
            sync();
        }
    }

    public boolean isFinalMomentLooseEnd(UUID playerUuid) {
        return playerUuid != null && finalMomentLooseEnds.contains(playerUuid);
    }

    public void snapshotRoundTraits(UUID playerUuid, Collection<Identifier> traitIds) {
        roundTraitSnapshots.put(playerUuid, RetiredTraitIds.filter(traitIds));
    }

    public List<Identifier> getRoundTraitSnapshot(UUID playerUuid) {
        return roundTraitSnapshots.getOrDefault(playerUuid, List.of());
    }

    public void snapshotDeathTraits(UUID playerUuid, Collection<Identifier> traitIds) {
        deathTraitSnapshots.put(playerUuid, RetiredTraitIds.filter(traitIds));
        sync();
    }

    public List<Identifier> getDeathTraitSnapshot(UUID playerUuid) {
        return deathTraitSnapshots.getOrDefault(playerUuid, List.of());
    }

    public void sync() {
        KEY.sync(world);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity player) {
        return true;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        TraitSyncVisibility.Recipient view = TraitPlayerComponent.syncRecipient(recipient);
        writeIdentifierSet(buf, disabledTraits);
        // Same layout for everyone; hidden round state is written as empty for recipients outside its audience.
        // 所有接收者使用同一布局；不在可见范围内的接收者收到空的本局隐藏状态。
        writeIdentifierSet(buf, TraitSyncVisibility.usedUniqueTraitsFor(view, usedUniqueTraits));
        Map<UUID, List<Identifier>> visibleDeathTraitSnapshots =
                TraitSyncVisibility.deathTraitSnapshotsFor(view, deathTraitSnapshots);
        buf.writeVarInt(visibleDeathTraitSnapshots.size());
        for (Map.Entry<UUID, List<Identifier>> entry : visibleDeathTraitSnapshots.entrySet()) {
            buf.writeUuid(entry.getKey());
            writeIdentifierSet(buf, entry.getValue());
        }
        buf.writeFloat(traitSlotRollChance);
        buf.writeBoolean(finalMomentActive);
        writeUuidSet(buf, finalMomentLooseEnds);
        Map<UUID, Long> deadlines = lastEscape.activeDeadlines(world.getTime());
        buf.writeVarInt(deadlines.size());
        deadlines.forEach((uuid, deadline) -> { buf.writeUuid(uuid); buf.writeLong(deadline); });
        // Only the recipient's persistent visual state is disclosed; no hidden trait IDs.
        buf.writeBoolean(lastEscape.hasGrayscale(recipient.getUuid()));
        buf.writeUuid(recipient.getUuid());
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        readIdentifierSet(buf, disabledTraits);
        readIdentifierSet(buf, usedUniqueTraits);
        deathTraitSnapshots.clear();
        int size = buf.readVarInt();
        for (int i = 0; i < size; i++) {
            UUID uuid = buf.readUuid();
            LinkedHashSet<Identifier> ids = new LinkedHashSet<>();
            readIdentifierSet(buf, ids);
            deathTraitSnapshots.put(uuid, new ArrayList<>(ids));
        }
        // Added after the original synced fields so older packets can still fall back safely.
        // 添加在原同步字段之后，让旧格式数据包可以安全回退到默认值。
        traitSlotRollChance = buf.readableBytes() > 0
                ? TraitSlotRollChance.normalize(buf.readFloat())
                : TraitSlotRollChance.DEFAULT;
        finalMomentActive = buf.readableBytes() > 0 && buf.readBoolean();
        finalMomentLooseEnds.clear();
        if (buf.readableBytes() > 0) {
            readUuidSet(buf, finalMomentLooseEnds);
        }
        lastEscapeClientDeadlines.clear();
        lastEscapeGrayscaleOwner = null;
        if (buf.readableBytes() > 0) {
            int count = buf.readVarInt();
            for (int i = 0; i < count; i++) lastEscapeClientDeadlines.put(buf.readUuid(), buf.readLong());
            boolean grayscale = buf.readBoolean();
            UUID owner = buf.readUuid();
            if (grayscale) lastEscapeGrayscaleOwner = owner;
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tag.put("DisabledTraits", toNbt(disabledTraits));
        tag.putFloat(TraitSlotRollChance.NBT_KEY, traitSlotRollChance);
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Match existing round memory: game rounds themselves are not persisted across restarts.
        lastEscape.clear();
        lastEscapeClientDeadlines.clear();
        lastEscapeGrayscaleOwner = null;
        disabledTraits.clear();
        fromNbt(tag.getList("DisabledTraits", NbtElement.STRING_TYPE), disabledTraits);
        traitSlotRollChance = tag.contains(TraitSlotRollChance.NBT_KEY, NbtElement.NUMBER_TYPE)
                ? TraitSlotRollChance.normalize(tag.getFloat(TraitSlotRollChance.NBT_KEY))
                : TraitSlotRollChance.DEFAULT;
        finalMomentActive = false;
        finalMomentLooseEnds.clear();
    }

    private static void writeUuidSet(RegistryByteBuf buf, Collection<UUID> uuids) {
        buf.writeVarInt(uuids.size());
        for (UUID uuid : uuids) {
            buf.writeUuid(uuid);
        }
    }

    private static void readUuidSet(RegistryByteBuf buf, Set<UUID> uuids) {
        uuids.clear();
        int size = buf.readVarInt();
        for (int i = 0; i < size; i++) {
            uuids.add(buf.readUuid());
        }
    }
}
