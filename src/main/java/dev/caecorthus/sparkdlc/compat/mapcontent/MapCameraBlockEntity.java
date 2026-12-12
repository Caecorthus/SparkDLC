/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block_entity.CameraBlockEntity,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC with the exact historical NBT keys:
 * facing/broken/dynamic_module/infrared_scanner/laser_module/laser_cooldown.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Camera payload: facing (string), the broken countdown ticking down every tick, the three
 * module flags the central-control role once installed, and the laser cooldown counting down on
 * the server in one-second sync steps — the module installers need the role framework the DLC
 * deliberately does not ship, but stored module state survives verbatim and the timers run.
 * <p>
 * 摄像头数据：facing（字符串）、每 tick 递减的失灵倒计时、中控员职业曾安装的三个模块标记、
 * 服务端每秒同步推进的激光冷却——模块安装依赖 DLC 有意不引入的职业框架，但已存储的模块状态
 * 逐字段保留，计时照常运行。
 */
public class MapCameraBlockEntity extends BlockEntity {
    public static final int LASER_MODULE_COOLDOWN_TICKS = 120 * 20;

    private Direction facing = Direction.NORTH;
    private int broken;
    private boolean dynamicModule;
    private boolean infraredScanner;
    private boolean laserModule;
    private int laserCooldown;

    public MapCameraBlockEntity(BlockPos pos, BlockState state) {
        super(MapContentBlocks.cameraEntityType(), pos, state);
        if (state.contains(Properties.HORIZONTAL_FACING)) {
            this.facing = state.get(Properties.HORIZONTAL_FACING);
        }
    }

    public boolean isBroken() {
        return broken > 0;
    }

    public int brokenTime() {
        return broken;
    }

    public void setBroken(int time) {
        this.broken = time;
        sync();
    }

    public boolean hasDynamicModule() {
        return dynamicModule;
    }

    public boolean hasInfraredScanner() {
        return infraredScanner;
    }

    public boolean hasLaserModule() {
        return laserModule;
    }

    public void installDynamicModule() {
        this.dynamicModule = true;
        sync();
    }

    public void installInfraredScanner() {
        this.infraredScanner = true;
        sync();
    }

    public void installLaserModule() {
        this.laserModule = true;
        this.laserCooldown = 0;
        sync();
    }

    public boolean canRotateView() {
        return this.dynamicModule && !isBroken();
    }

    public int laserCooldown() {
        return laserCooldown;
    }

    public void markLaserFired() {
        this.laserCooldown = LASER_MODULE_COOLDOWN_TICKS;
        sync();
    }

    public Direction cameraFacing() {
        return facing;
    }

    /** Round reset: module state belongs to one round, so it clears with it. / 回合重置：模块状态属一局之内，随局清空。 */
    public void reset() {
        this.broken = 0;
        this.dynamicModule = false;
        this.infraredScanner = false;
        this.laserModule = false;
        this.laserCooldown = 0;
        sync();
    }

    public static void tick(World world, BlockPos pos, BlockState state, MapCameraBlockEntity camera) {
        if (camera.broken > 0) {
            camera.broken--;
            if (camera.broken == 0) {
                camera.sync();
            }
        }
        if (!world.isClient && camera.laserCooldown > 0) {
            camera.laserCooldown--;
            if (camera.laserCooldown == 0 || camera.laserCooldown % 20 == 0) {
                camera.sync();
            }
        }
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        nbt.putString("facing", facing.asString());
        nbt.putInt("broken", broken);
        nbt.putBoolean("dynamic_module", dynamicModule);
        nbt.putBoolean("infrared_scanner", infraredScanner);
        nbt.putBoolean("laser_module", laserModule);
        nbt.putInt("laser_cooldown", laserCooldown);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        this.broken = nbt.getInt("broken");
        if (nbt.contains("facing")) {
            Direction parsed = Direction.byName(nbt.getString("facing"));
            if (parsed != null) {
                this.facing = parsed;
            }
        } else if (getCachedState().contains(Properties.HORIZONTAL_FACING)) {
            this.facing = getCachedState().get(Properties.HORIZONTAL_FACING);
        }
        this.dynamicModule = nbt.getBoolean("dynamic_module");
        this.infraredScanner = nbt.getBoolean("infrared_scanner");
        this.laserModule = nbt.getBoolean("laser_module");
        this.laserCooldown = nbt.getInt("laser_cooldown");
    }

    private void sync() {
        if (world != null && !world.isClient) {
            markDirty();
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
        }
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
