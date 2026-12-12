/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block_entity.ToiletBlockEntity,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC with the exact historical NBT keys
 * (hasPoison/poisoner/playerUUID/satTime/messageShown). The poison countdown is server-authoritative
 * here instead of the original's loose client-side scheduler: two seconds after a player sits on a
 * poisoned toilet they die of poison, then the toilet resets.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The toilet payload: the poison flag with its poisoner, the seated player and the sat time,
 * plus the one-shot message flag — all under the exact keys the old maps store. The server tick
 * watches the sitter: when a poisoned toilet has carried them for two seconds they die of
 * {@code wathe}'s poison death reason, the original poison effect standing in for the role-only
 * affliction framework.
 * <p>
 * 马桶数据：毒药标记及下毒者、乘坐者与坐下时刻，以及一次性消息标记——全部使用旧地图存储的精确键名。
 * 服务端 tick 监视乘坐者：被下毒的马桶承载满两秒后，乘坐者死于 wathe 的毒药死因，以原中毒效果替代
 * 仅职业框架才有的痛苦框架。
 */
public class MapToiletBlockEntity extends BlockEntity {
    private static final long POISON_DELAY_MILLIS = 2000L;
    private static final long MESSAGE_DELAY_MILLIS = 6000L;

    private boolean hasPoison;
    @Nullable
    private UUID poisoner;
    @Nullable
    private UUID playerUUID;
    private long satTime;
    private boolean messageShown;

    public MapToiletBlockEntity(BlockPos pos, BlockState state) {
        super(MapContentBlocks.toiletEntityType(), pos, state);
    }

    public boolean hasPoison() {
        return hasPoison;
    }

    public void setHasPoison(boolean hasPoison, @Nullable UUID poisoner) {
        this.hasPoison = hasPoison;
        this.poisoner = poisoner;
        sync();
    }

    public @Nullable UUID poisoner() {
        return poisoner;
    }

    public void playerSat(UUID playerUUID) {
        this.playerUUID = playerUUID;
        this.satTime = System.currentTimeMillis();
        this.messageShown = false;
        sync();
    }

    public boolean shouldShowMessage() {
        if (messageShown || playerUUID == null) {
            return false;
        }
        return System.currentTimeMillis() - satTime >= MESSAGE_DELAY_MILLIS;
    }

    public void markMessageShown() {
        this.messageShown = true;
        sync();
    }

    public void reset() {
        this.hasPoison = false;
        this.poisoner = null;
        this.playerUUID = null;
        this.satTime = 0;
        this.messageShown = false;
        sync();
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, MapToiletBlockEntity toilet) {
        if (!toilet.hasPoison || toilet.playerUUID == null) {
            return;
        }
        if (System.currentTimeMillis() - toilet.satTime < POISON_DELAY_MILLIS) {
            return;
        }
        ServerPlayerEntity player = world.getServer() == null ? null
                : world.getServer().getPlayerManager().getPlayer(toilet.playerUUID);
        if (player == null || !player.isAlive()) {
            toilet.reset();
            return;
        }
        boolean stillSeated = player.getVehicle() instanceof MapSeatEntity seat && pos.equals(seat.getSeatPos());
        if (!stillSeated) {
            return;
        }
        if (GameFunctions.isPlayerAliveAndSurvival(player) || GameFunctions.isPlayerPlayingAndAlive(player)) {
            MapHazardStrike.strike(player, true, null, GameConstants.DeathReasons.POISON, false);
        }
        toilet.reset();
    }

    private void sync() {
        if (world != null && !world.isClient) {
            markDirty();
            world.updateListeners(pos, getCachedState(), getCachedState(), net.minecraft.block.Block.NOTIFY_LISTENERS);
        }
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        nbt.putBoolean("hasPoison", this.hasPoison);
        if (this.poisoner != null) {
            nbt.putUuid("poisoner", this.poisoner);
        }
        if (this.playerUUID != null) {
            nbt.putUuid("playerUUID", this.playerUUID);
        }
        nbt.putLong("satTime", this.satTime);
        nbt.putBoolean("messageShown", this.messageShown);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        this.hasPoison = nbt.getBoolean("hasPoison");
        this.poisoner = nbt.containsUuid("poisoner") ? nbt.getUuid("poisoner") : null;
        this.playerUUID = nbt.containsUuid("playerUUID") ? nbt.getUuid("playerUUID") : null;
        this.satTime = nbt.getLong("satTime");
        this.messageShown = nbt.getBoolean("messageShown");
    }

    @Override
    public @Nullable BlockEntityUpdateS2CPacket toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
        return createNbt(registryLookup);
    }
}
