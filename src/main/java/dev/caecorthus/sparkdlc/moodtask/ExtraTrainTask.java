/*
 * Behavioral port of StarRailExpress's eight non-scene mood tasks (io.wifi.starrailexpress.cca.SREPlayerTaskComponent:
 * ReadBookTask, ExerciseTask, MeditateTask, BatheTask, ToiletTask, ChairTask, NoteBlockTask, BeAloneTask; the seat
 * test of io.wifi.starrailexpress.util.BlockTypeChecker#isSeatEntity and the sprinkler test of
 * io.wifi.starrailexpress.game.GameWorld#isUnderSprinklers), licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress (commit 3dba73fa6).
 */

package dev.caecorthus.sparkdlc.moodtask;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapSeatEntity;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapToiletBlock;
import dev.doctor4t.wathe.block.entity.SeatEntity;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.index.tag.WatheBlockTags;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.LecternScreenHandler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.BlockView;
import org.jetbrains.annotations.Nullable;

/**
 * One appended mood task. Wathe ticks it on the server inside {@code PlayerMoodComponent#serverTick}; every tick the
 * condition of its {@link ExtraMoodTaskKind} holds counts one down, and it is fulfilled at zero. The note-block task
 * does not tick: each note the player plays counts one down ({@link #notePlayed()}). The NBT matches Wathe's own timed
 * tasks ({@code type} ordinal plus {@code timer}), so Wathe's save and load run unchanged; a missing {@code timer}
 * means a fresh task with the full amount, which lets {@code Task#setFunction} build a new task from an empty tag.
 * 一项追加的理智任务。Wathe 在服务端的 {@code PlayerMoodComponent#serverTick} 中驱动它；其 {@link ExtraMoodTaskKind} 的
 * 条件每成立一刻就减一，归零即完成。音符盒任务不靠 tick：玩家每弹奏一个音符减一（{@link #notePlayed()}）。NBT 与 Wathe
 * 自身的计时任务一致（{@code type} 序号加 {@code timer}），因此 Wathe 的存取原样运行；缺少 {@code timer} 表示全量的新任务，
 * 使 {@code Task#setFunction} 能从空标签构造新任务。
 */
public final class ExtraTrainTask implements PlayerMoodComponent.TrainTask {
    /** Squared movement per tick still counted as keeping still while meditating. / 冥想时仍算静止的每刻位移平方。 */
    static final double STILL_SQUARED = 1.0E-4;
    /** Horizontal and vertical reach of "someone nearby" for the alone task. / “附近有人”的水平与竖直范围。 */
    static final double ALONE_HORIZONTAL = 4.0, ALONE_VERTICAL = 3.0;
    /** Blocks above the feet searched for a sprinkler (the feet block included). / 脚部向上搜索花洒的格数（含脚部格）。 */
    static final int SPRINKLER_REACH = 4;

    private final ExtraMoodTaskKind kind;
    private int remaining;
    private double lastX = Double.NaN, lastY = Double.NaN, lastZ = Double.NaN;

    public ExtraTrainTask(ExtraMoodTaskKind kind, int remaining) {
        this.kind = kind;
        this.remaining = Math.max(0, remaining);
    }

    /** A fresh task with the kind's full amount. / 全量的新任务。 */
    public ExtraTrainTask(ExtraMoodTaskKind kind) {
        this(kind, kind.amount);
    }

    /** Wathe's {@code setFunction}: the saved timer, or a fresh task when the tag carries none. / 读取已存的计时，无则新建。 */
    static ExtraTrainTask fromNbt(ExtraMoodTaskKind kind, NbtCompound nbt) {
        return nbt.contains("timer") ? new ExtraTrainTask(kind, nbt.getInt("timer")) : new ExtraTrainTask(kind);
    }

    public ExtraMoodTaskKind kind() {
        return kind;
    }

    public int remaining() {
        return remaining;
    }

    @Override
    public void tick(PlayerEntity player) {
        if (remaining <= 0 || kind == ExtraMoodTaskKind.NOTE_BLOCK) {
            return;
        }
        if (holds(player)) {
            remaining--;
        }
    }

    /** One note played by the owner; only the note-block task counts it. / 本人弹奏了一个音符；只有音符盒任务计数。 */
    public void notePlayed() {
        if (kind == ExtraMoodTaskKind.NOTE_BLOCK && remaining > 0) {
            remaining--;
        }
    }

    private boolean holds(PlayerEntity player) {
        return switch (kind) {
            case READ_BOOK -> player.currentScreenHandler instanceof LecternScreenHandler;
            case EXERCISE -> onExerciseFloor(player.getWorld(), player.getBlockPos());
            case MEDITATE -> keepsStillCrouching(player);
            case BATHE -> bathing(player);
            case TOILET -> onToilet(player);
            case CHAIR -> isSeat(player.getVehicle());
            case BE_ALONE -> alone(player);
            case NOTE_BLOCK -> false;
        };
    }

    /**
     * Crouching with no movement since the previous tick. The server never learns a player's own velocity, so the
     * position delta stands in for StarRailExpress's velocity test; the first tick only records the position.
     * 蹲下且自上一刻起没有移动。服务端不掌握玩家自身的速度，因此以位置差代替残月的速度判断；第一刻只记录位置。
     */
    private boolean keepsStillCrouching(PlayerEntity player) {
        double dx = player.getX() - lastX, dy = player.getY() - lastY, dz = player.getZ() - lastZ;
        lastX = player.getX();
        lastY = player.getY();
        lastZ = player.getZ();
        return player.isInSneakingPose() && dx * dx + dy * dy + dz * dz < STILL_SQUARED;
    }

    /** Shared with navigation, measured at the player's feet. / 与导航共用，以玩家脚部为准。 */
    public static boolean onExerciseFloor(BlockView world, BlockPos feet) {
        return world.getBlockState(feet.down()).isOf(Blocks.BLACK_CONCRETE);
    }

    public static boolean bathing(PlayerEntity player) {
        return player.isTouchingWater() || underSprinkler(player.getWorld(), player.getBlockPos());
    }

    public static boolean underSprinkler(BlockView world, BlockPos feet) {
        for (int y = 0; y < SPRINKLER_REACH; y++) {
            if (world.getBlockState(feet.up(y)).isIn(WatheBlockTags.SPRINKLERS)) {
                return true;
            }
        }
        return false;
    }

    /** Wathe's couches, chairs and stools and the map-content seats (toilets included). / Wathe 与地图内容的座位。 */
    static boolean isSeat(@Nullable Entity vehicle) {
        return vehicle instanceof SeatEntity || vehicle instanceof MapSeatEntity;
    }

    private static boolean onToilet(PlayerEntity player) {
        BlockPos seat = player.getVehicle() instanceof MapSeatEntity mapSeat ? mapSeat.getSeatPos()
                : player.getVehicle() instanceof SeatEntity watheSeat ? watheSeat.getSeatPos() : null;
        return seat != null && player.getWorld().getBlockState(seat).getBlock() instanceof MapToiletBlock;
    }

    private static boolean alone(PlayerEntity player) {
        Box around = player.getBoundingBox().expand(ALONE_HORIZONTAL, ALONE_VERTICAL, ALONE_HORIZONTAL);
        return player.getWorld().getEntitiesByClass(PlayerEntity.class, around,
                other -> other != player && other.isAlive() && !other.isSpectator()).isEmpty();
    }

    @Override
    public boolean isFulfilled(PlayerEntity player) {
        return remaining <= 0;
    }

    @Override
    public String getName() {
        return kind.key;
    }

    @Override
    public PlayerMoodComponent.Task getType() {
        return ExtraMoodTasks.task(kind);
    }

    @Override
    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putInt("type", getType().ordinal());
        nbt.putInt("timer", remaining);
        return nbt;
    }
}
