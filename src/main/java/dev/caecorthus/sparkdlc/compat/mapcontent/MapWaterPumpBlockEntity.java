/*
 * Behavioral port of StarRailExpress's WaterPumpBlockEntity, GPL-3.0 by its authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Fabric/Yarn port with the exact historical NBT keys Clicks/CooldownTicks.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Pump payload: the crank count toward the next bottle and the thirty-second rest after one is
 * dispensed, under the exact keys the attachments store.
 * <p>
 * 水泵数据：距下一瓶水的压杆次数与出水后的三十秒休息，使用附件存储的精确键名。
 */
public class MapWaterPumpBlockEntity extends BlockEntity {
    private static final int COOLDOWN_TICKS = 30 * 20;
    private int clicks;
    private int cooldownTicks;

    public MapWaterPumpBlockEntity(BlockPos pos, BlockState state) {
        super(MapContentBlocks.waterPumpEntityType(), pos, state);
    }

    public int click() {
        if (cooldownTicks > 0) {
            return -1;
        }
        clicks++;
        markDirty();
        return clicks;
    }

    public void startCooldown() {
        clicks = 0;
        cooldownTicks = COOLDOWN_TICKS;
        markDirty();
    }

    public boolean isCoolingDown() {
        return cooldownTicks > 0;
    }

    public static void serverTick(MapWaterPumpBlockEntity pump) {
        if (pump.cooldownTicks > 0) {
            pump.cooldownTicks--;
            if (pump.cooldownTicks == 0) {
                pump.markDirty();
            }
        }
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        nbt.putInt("Clicks", clicks);
        nbt.putInt("CooldownTicks", cooldownTicks);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        clicks = nbt.getInt("Clicks");
        cooldownTicks = nbt.getInt("CooldownTicks");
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
