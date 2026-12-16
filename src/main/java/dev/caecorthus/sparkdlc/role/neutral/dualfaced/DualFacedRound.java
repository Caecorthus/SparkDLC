package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Round state. Clients get the public phase, their own stamina flag and whether a Dancer's feign holds them; pair
 * and revenge data stay private.
 * 本局状态。客户端仅接收公开的时刻、自己的体力标记以及自己是否正被独舞者假死，搭档与复仇数据仍保留在服务端。 */
public final class DualFacedRound implements AutoSyncedComponent {
    public static final ComponentKey<DualFacedRound> KEY =
            ComponentRegistry.getOrCreate(SparkDLC.id("dual_faced_round"), DualFacedRound.class);

    enum Phase { UNBOUND, OATH, CURTAIN, HARVEST }

    int entrants;
    int kills;
    Phase phase = Phase.UNBOUND;
    UUID gun, blade;
    /** Avenger to revenge target. / 复仇者 → 复仇对象。 */
    final Map<UUID, UUID> avengers = new LinkedHashMap<>();
    final Set<UUID> dancers = new LinkedHashSet<>();
    /** Linked deaths owed by players who were offline when they fell due; never saved, applied on rejoin.
     * 应死时离线的玩家所欠的连带死亡；不写入存档，重新加入时执行。 */
    final Map<UUID, Identifier> pendingDeaths = new HashMap<>();
    boolean gunShield, bladeShield;
    long entranceTime = -1;
    private @Nullable UUID clientMomentRunner;
    private boolean clientDancerMusic;
    private boolean clientDancerFeigned;

    public DualFacedRound(World world) {}

    void reset(int size) {
        entrants = size;
        endOath();
        avengers.clear();
        dancers.clear();
        pendingDeaths.clear();
        entranceTime = -1;
    }

    /** Ends the sworn pair only; avengers, dancers and owed deaths are other pairs' state.
     * 只结束影誓搭档；复仇者、独舞者与待执行的死亡属于其他状态。 */
    void endOath() {
        kills = 0;
        phase = Phase.UNBOUND;
        gun = blade = null;
        gunShield = bladeShield = false;
    }

    boolean isBound(@Nullable UUID id) {
        return id != null && (id.equals(gun) || id.equals(blade));
    }

    boolean hasMomentStamina(UUID player, boolean client) {
        return client ? player.equals(clientMomentRunner)
                : (phase == Phase.CURTAIN || phase == Phase.HARVEST) && isBound(player);
    }

    public @Nullable SoundEvent oathMusic() {
        return switch (phase) {
            case CURTAIN -> SparkDlcSounds.DUAL_FACED_CURTAIN;
            case HARVEST -> SparkDlcSounds.DUAL_FACED_HARVEST;
            default -> null;
        };
    }

    public boolean dancerMusic(boolean client) {
        return client ? clientDancerMusic : !dancers.isEmpty() && entranceTime < 0;
    }

    /**
     * Client only: whether a Dancer's feign holds {@code player}. A client is told about its own player alone
     * ({@code DancerFeignService} syncs when a feign starts and ends).
     * 仅客户端：{@code player} 是否正被独舞者假死。客户端只知道自己玩家的情况（{@code DancerFeignService} 在假死开始与结束时同步）。
     */
    boolean clientDancerFeigned(PlayerEntity player) {
        return clientDancerFeigned && player.isMainPlayer();
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(phase.ordinal());
        boolean unlimited = hasMomentStamina(recipient.getUuid(), false);
        buf.writeBoolean(unlimited);
        if (unlimited) buf.writeUuid(recipient.getUuid());
        buf.writeBoolean(dancerMusic(false));
        buf.writeBoolean(DancerFeignService.isFeigned(recipient.getUuid()));
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        int ordinal = buf.readVarInt();
        var phases = Phase.values();
        phase = ordinal >= 0 && ordinal < phases.length ? phases[ordinal] : Phase.UNBOUND;
        clientMomentRunner = buf.readBoolean() ? buf.readUuid() : null;
        clientDancerMusic = buf.isReadable() && buf.readBoolean();
        clientDancerFeigned = buf.isReadable() && buf.readBoolean();
    }

    static Phase nextPhase(int entrants, int kills, boolean civiliansAlive, boolean killersAlive) {
        if (kills >= entrants / 6 + 1) return Phase.CURTAIN;
        return civiliansAlive && killersAlive ? Phase.OATH : Phase.HARVEST;
    }

    boolean consumeShield(UUID id) {
        if (phase != Phase.CURTAIN) return false;
        if (id.equals(gun) && gunShield) {
            gunShield = false;
            return true;
        }
        if (id.equals(blade) && bladeShield) {
            bladeShield = false;
            return true;
        }
        return false;
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registries) {
        tag.putInt("Entrants", entrants);
        tag.putInt("Kills", kills);
        tag.putString("Phase", phase.name());
        put(tag, "Gun", gun);
        put(tag, "Blade", blade);
        NbtList hunts = new NbtList();
        avengers.forEach((avenger, target) -> {
            NbtCompound hunt = new NbtCompound();
            hunt.putUuid("Avenger", avenger);
            hunt.putUuid("Target", target);
            hunts.add(hunt);
        });
        if (!hunts.isEmpty()) tag.put("Avengers", hunts);
        NbtList dancing = new NbtList();
        for (UUID dancer : dancers) dancing.add(NbtHelper.fromUuid(dancer));
        if (!dancing.isEmpty()) tag.put("Dancers", dancing);
        tag.putBoolean("GunShield", gunShield);
        tag.putBoolean("BladeShield", bladeShield);
        tag.putLong("EntranceTime", entranceTime);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registries) {
        reset(tag.getInt("Entrants"));
        kills = tag.getInt("Kills");
        for (Phase value : Phase.values()) {
            if (value.name().equals(tag.getString("Phase"))) phase = value;
        }
        gun = uuid(tag, "Gun");
        blade = uuid(tag, "Blade");
        for (NbtElement element : tag.getList("Avengers", NbtElement.COMPOUND_TYPE)) {
            NbtCompound hunt = (NbtCompound) element;
            UUID avenger = uuid(hunt, "Avenger");
            UUID target = uuid(hunt, "Target");
            if (avenger != null && target != null) avengers.put(avenger, target);
        }
        for (NbtElement element : tag.getList("Dancers", NbtElement.INT_ARRAY_TYPE)) {
            dancers.add(NbtHelper.toUuid(element));
        }
        gunShield = tag.getBoolean("GunShield");
        bladeShield = tag.getBoolean("BladeShield");
        if (tag.contains("EntranceTime")) entranceTime = tag.getLong("EntranceTime");
    }

    private static void put(NbtCompound tag, String key, @Nullable UUID id) {
        if (id != null) tag.putUuid(key, id);
    }

    private static @Nullable UUID uuid(NbtCompound tag, String key) {
        return tag.containsUuid(key) ? tag.getUuid(key) : null;
    }
}
