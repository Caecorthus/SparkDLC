package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.record.GameRecordManager;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Direction;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentProvider;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * Per-player Stowaway state ({@code sparkdlc:stowaway_player}): the camouflage, both cooldowns (absolute world ticks,
 * 0 = not opened this round), the heartbeat and exposure, and the earned shield layers a civilian killer of a
 * camouflaged Stowaway holds. Saved with the player, so a player who leaves mid-round resumes; the recorded match id
 * clears it once Wathe's match has changed. {@code ResetPlayer}, round end and a committed death clear it too.
 * 每名玩家的偷渡客状态（{@code sparkdlc:stowaway_player}）：变色、两个冷却（世界绝对 tick，0 表示本局尚未开启）、心跳与暴露，
 * 以及击杀已变色偷渡客的平民所获得的护盾层数。随玩家存档，因此中途离开的玩家回来后可继续；记录的对局 id 与 Wathe 当前对局
 * 不同时清空。{@code ResetPlayer}、对局结束与确认死亡也会清空。
 */
public final class StowawayPlayerComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<StowawayPlayerComponent> KEY =
            ComponentRegistry.getOrCreate(SparkDLC.id("stowaway_player"), StowawayPlayerComponent.class);

    public record Camouflage(BlockState block, Direction face) {}

    private final PlayerEntity owner;
    private @Nullable Camouflage camouflage;
    private @Nullable UUID matchId;
    private long camouflageReadyAt;
    private long whistleReadyAt;
    private int heartbeat;
    private int proximityTicks;
    private int shieldLayers;
    private boolean exposed;

    public StowawayPlayerComponent(PlayerEntity owner) {
        this.owner = owner;
    }

    public @Nullable Camouflage camouflage() { return camouflage; }
    public long camouflageReadyAt() { return camouflageReadyAt; }
    public long whistleReadyAt() { return whistleReadyAt; }
    public int heartbeat() { return heartbeat; }
    public boolean exposed() { return exposed; }
    public int shieldLayers() { return shieldLayers; }

    void open(long now) {
        matchId = currentMatch();
        camouflage = null;
        heartbeat = proximityTicks = 0;
        exposed = false;
        camouflageReadyAt = whistleReadyAt = now + StowawayRules.OPENING_TICKS;
        KEY.sync(owner);
    }

    void clear() {
        if (camouflageReadyAt == 0 && shieldLayers == 0 && !exposed && camouflage == null) return;
        camouflage = null;
        camouflageReadyAt = whistleReadyAt = 0;
        matchId = null;
        heartbeat = proximityTicks = shieldLayers = 0;
        exposed = false;
        KEY.sync(owner);
    }

    void applyCamouflage(Camouflage next, long now) {
        matchId = currentMatch();
        camouflage = Objects.requireNonNull(next);
        camouflageReadyAt = now + StowawayRules.CAMOUFLAGE_TICKS;
        KEY.sync(owner);
    }

    void startWhistleCooldown(long now) {
        whistleReadyAt = now + StowawayRules.WHISTLE_TICKS;
        KEY.sync(owner);
    }

    void tickHeartbeat(boolean nearby) {
        proximityTicks = nearby ? Math.max(0, proximityTicks) + 1 : Math.min(0, proximityTicks) - 1;
        if (proximityTicks > -2 && proximityTicks < 20) return;
        proximityTicks = 0;

        int next = Math.clamp(heartbeat + (nearby ? 1 : -1), 0, StowawayRules.HEARTBEAT_MAX);
        if (heartbeat == next) return;
        heartbeat = next;
        boolean nextExposed = heartbeat == StowawayRules.HEARTBEAT_MAX;
        if (exposed != nextExposed) {
            exposed = nextExposed;
            KEY.sync(owner);
        } else {
            syncOwner();
        }
    }

    void addShield() {
        matchId = currentMatch();
        shieldLayers++;
        syncOwner();
    }

    boolean consumeShield() {
        validateMatch();
        if (shieldLayers == 0) return false;
        shieldLayers--;
        syncOwner();
        return true;
    }

    private void syncOwner() {
        if (owner instanceof ServerPlayerEntity player) KEY.syncWith(player, (ComponentProvider) player);
    }

    @Override
    public void serverTick() {
        if (!(owner instanceof ServerPlayerEntity player)) return;
        validateMatch();
        StowawaySkills.tick(player, this);
    }

    private void validateMatch() {
        if (matchId != null && !matchId.equals(currentMatch())) clear();
    }

    private static @Nullable UUID currentMatch() {
        var match = GameRecordManager.getCurrentMatch();
        return GameRecordManager.hasActiveMatch() && match != null ? match.getMatchId() : null;
    }

    /** Tracks disguise and exposure publicly. Heartbeat, cooldown and shield counts belong to the owner.
     * 对外同步伪装与暴露状态；心跳、冷却和护盾层数仅同步给本人。 */
    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(camouflage != null);
        if (camouflage != null) {
            buf.writeVarInt(Block.getRawIdFromState(camouflage.block()));
            buf.writeEnumConstant(camouflage.face());
        }
        buf.writeBoolean(exposed);
        buf.writeBoolean(recipient == owner);
        if (recipient == owner) {
            buf.writeVarLong(camouflageReadyAt);
            buf.writeVarLong(whistleReadyAt);
            buf.writeVarInt(heartbeat);
            buf.writeVarInt(shieldLayers);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        camouflage = buf.readBoolean()
                ? new Camouflage(Block.getStateFromRawId(buf.readVarInt()), buf.readEnumConstant(Direction.class)) : null;
        exposed = buf.readBoolean();
        if (buf.readBoolean()) {
            camouflageReadyAt = buf.readVarLong();
            whistleReadyAt = buf.readVarLong();
            heartbeat = buf.readVarInt();
            shieldLayers = buf.readVarInt();
        }
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registries) {
        if (camouflage != null) {
            tag.put("Block", NbtHelper.fromBlockState(camouflage.block()));
            tag.putString("Face", camouflage.face().asString());
        }
        if (matchId != null) tag.putUuid("Match", matchId);
        if (camouflageReadyAt > 0) tag.putLong("CamouflageReadyAt", camouflageReadyAt);
        if (whistleReadyAt > 0) tag.putLong("WhistleReadyAt", whistleReadyAt);
        if (heartbeat > 0) tag.putInt("Heartbeat", heartbeat);
        if (shieldLayers > 0) tag.putInt("ShieldLayers", shieldLayers);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registries) {
        Direction face = Direction.byName(tag.getString("Face"));
        camouflage = face != null && tag.contains("Block")
                ? new Camouflage(NbtHelper.toBlockState(registries.getWrapperOrThrow(RegistryKeys.BLOCK),
                        tag.getCompound("Block")), face) : null;
        matchId = tag.containsUuid("Match") ? tag.getUuid("Match") : null;
        camouflageReadyAt = tag.getLong("CamouflageReadyAt");
        whistleReadyAt = tag.getLong("WhistleReadyAt");
        heartbeat = Math.clamp(tag.getInt("Heartbeat"), 0, StowawayRules.HEARTBEAT_MAX);
        shieldLayers = Math.max(0, tag.getInt("ShieldLayers"));
        exposed = heartbeat == StowawayRules.HEARTBEAT_MAX;
        proximityTicks = 0;
    }
}
