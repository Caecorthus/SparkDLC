/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.scene.HurricaneDeviceBlock and
 * HurricaneDeviceBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The vortex spawning is owned by the scene
 * climate of a live round, which reads the same configuration the scene markers archive; the
 * block keeps the original model contract and the entity payload keys verbatim.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

/**
 * Hurricane device: a plain full-cube machine block whose entity stores the configuration the
 * archive carries — {@code Radius} (1..100, default 6), {@code Height} (2..325, default 8),
 * {@code Persistent} (default true), {@code SpawnIntervalSeconds} (default 20) and
 * {@code DurationSeconds} (default 12), plus the runtime {@code Hurricane} uuid and the
 * {@code NextSpawnTick} countdown, exactly the original keys.
 * <p>
 * 飓风装置：普通整格机器方块，其实体保存归档携带的配置——Radius（1..100，默认 6）、Height
 * （2..325，默认 8）、Persistent（默认 true）、SpawnIntervalSeconds（默认 20）与
 * DurationSeconds（默认 12），外加运行时 Hurricane UUID 与 NextSpawnTick 倒计时，与原版键完全一致。
 */
public class OriginalHurricaneDeviceBlock extends Block implements BlockEntityProvider {
    public OriginalHurricaneDeviceBlock(Settings settings) {
        super(settings);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /**
     * The device payload under {@code noellesroles:hurricane_device}, reading and writing the
     * original keys and clamps verbatim. The live spawning belongs to the scene climate; this
     * entity only keeps the data exactly as the archive stores it.
     * <p>
     * noellesroles:hurricane_device 下的装置载荷，按原版逐字读写键与夹取范围。活体生成归场景气候；
     * 本实体只按归档原样保存数据。
     */
    public static class Entity extends BlockEntity {
        private @Nullable UUID hurricaneUuid;
        private int radius = 6;
        private double height = 8.0D;
        private boolean persistent = true;
        private int spawnIntervalSeconds = 20;
        private int durationSeconds = 12;
        private long nextSpawnTick;

        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.NR, OriginalSceneBlocks.HURRICANE_DEVICE), pos, state);
        }

        public int radius() {
            return MathHelper.clamp(radius, 1, 100);
        }

        public double height() {
            return MathHelper.clamp(height, 2.0D, 325.0D);
        }

        public boolean persistent() {
            return persistent;
        }

        public int spawnIntervalSeconds() {
            return MathHelper.clamp(spawnIntervalSeconds, 1, 3600);
        }

        public int durationSeconds() {
            return MathHelper.clamp(durationSeconds, 1, 3600);
        }

        @Override
        protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.writeNbt(nbt, registryLookup);
            if (hurricaneUuid != null) {
                nbt.putUuid("Hurricane", hurricaneUuid);
            }
            nbt.putInt("Radius", radius);
            nbt.putDouble("Height", height);
            nbt.putBoolean("Persistent", persistent);
            nbt.putInt("SpawnIntervalSeconds", spawnIntervalSeconds);
            nbt.putInt("DurationSeconds", durationSeconds);
            nbt.putLong("NextSpawnTick", nextSpawnTick);
        }

        @Override
        protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.readNbt(nbt, registryLookup);
            hurricaneUuid = nbt.containsUuid("Hurricane") ? nbt.getUuid("Hurricane") : null;
            if (nbt.contains("Radius")) {
                radius = nbt.getInt("Radius");
            }
            if (nbt.contains("Height")) {
                height = nbt.getDouble("Height");
            }
            if (nbt.contains("Persistent")) {
                persistent = nbt.getBoolean("Persistent");
            }
            if (nbt.contains("SpawnIntervalSeconds")) {
                spawnIntervalSeconds = nbt.getInt("SpawnIntervalSeconds");
            }
            if (nbt.contains("DurationSeconds")) {
                durationSeconds = nbt.getInt("DurationSeconds");
            }
            if (nbt.contains("NextSpawnTick")) {
                nextSpawnTick = nbt.getLong("NextSpawnTick");
            }
        }
    }
}
