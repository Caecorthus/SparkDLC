package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 夏目安安's skill 2, Book Fangs (C2S {@code sparkdlc:use_natsume_book_fangs}): a straight wave of open books along
 * her horizontal facing, like the vanilla evoker's fang line. {@link NatsumeRules#FANGS_LENGTH} rows, row {@code i}
 * centred {@code i + 1} blocks ahead of her feet (1-block spacing, not the evoker's 1.25), three books per row at
 * lateral -1, 0 and +1. Every book is spawned at the cast ({@link NatsumeBookFangEntity}, visual only), standing on the
 * floor found like vanilla {@code conjureFangs}; row {@code i} rises for {@link NatsumeBookFangEntity#RISE_TICKS} and
 * snaps shut {@code RISE_TICKS + i} ticks after the cast, and this service resolves that row's hits one tick later,
 * so the wave takes about 23 ticks. A row bites every player whose feet are inside its footprint: forward
 * {@code [i + 0.5, i + 1.5)} blocks along the facing (centred on its books), {@code |lateral| <=}
 * {@link NatsumeRules#FANGS_HALF_WIDTH}, and within {@link #VERTICAL_REACH} blocks of the row's floor (her feet when no
 * floor was found), who passes {@link NatsumeService#isFangsVictim} (she is never one); each player at most once per
 * cast. The wave is server state per world, ticked at the end of the world tick, and is cancelled when she dies,
 * leaves, stops being an active Natsume or the round finalizes; nothing of it is kept per player.
 * 夏目安安的技能二「书页尖牙」（C2S {@code sparkdlc:use_natsume_book_fangs}）：沿她水平朝向的一道直线书页波，如同原版唤魔者
 * 的尖牙。共 {@link NatsumeRules#FANGS_LENGTH} 排，第 {@code i} 排中心位于她脚下前方 {@code i + 1} 格（间距 1 格，而非唤魔者的
 * 1.25），每排在横向 -1、0、+1 处各一本书。所有书在施放时生成（{@link NatsumeBookFangEntity}，仅视觉），按原版
 * {@code conjureFangs} 的方式立在找到的地面上；第 {@code i} 排升起 {@link NatsumeBookFangEntity#RISE_TICKS} 刻，在施放后
 * {@code RISE_TICKS + i} 刻合上，本服务在其后一刻结算该排的命中，因此整道波约需 23 刻。一排咬中脚部位于其范围内的每名玩家：
 * 沿朝向前方 {@code [i + 0.5, i + 1.5)} 格（以该排的书为中心）、横向 {@code <=} {@link NatsumeRules#FANGS_HALF_WIDTH}、与该排
 * 地面（找不到地面时为她的脚部高度）的高度差不超过 {@link #VERTICAL_REACH} 格，且通过 {@link NatsumeService#isFangsVictim}
 * （她自己永远不是）；每次施放每名玩家至多被咬一次。尖牙波是按世界保存的服务端状态，在世界刻结束时推进；她死亡、离开、
 * 不再是活动中的夏目安安或对局结算时取消；不按玩家保存任何状态。
 */
public final class NatsumeFangsService {
    /** Lateral offsets of the three books of a row. / 每排三本书的横向偏移。 */
    private static final int[] LATERAL = {-1, 0, 1};
    /** Most blocks between a victim's feet and the row's floor. / 受害者脚部与该排地面之间的最大高度差。 */
    static final double VERTICAL_REACH = 2.0D;
    /** Blocks below her feet the floor search goes (vanilla goes one). / 地面搜索向她脚下延伸的格数（原版为一格）。 */
    private static final int FLOOR_SEARCH_DEPTH = 2;
    /** Ticks from the cast to the bite of row 0's hits; row {@code i} is {@code i} ticks later. / 从施放到第 0 排结算命中的刻数。 */
    static final int FIRST_HIT_DELAY = NatsumeBookFangEntity.RISE_TICKS + 1;
    private static final BodyPart[] BITTEN_PARTS = {
            BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT
    };
    /** Pending waves per world; cleared on round finalize, world unload and server stop. / 各世界待结算的尖牙波。 */
    private static final Map<ServerWorld, List<Wave>> WAVES = new HashMap<>();
    private static boolean registered;

    private NatsumeFangsService() {
    }

    /** Called once from {@code NatsumeService.register}. / 由 {@code NatsumeService.register} 调用一次。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            tick(world);
            for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
                NatsumePurpleTasks.tick(player);
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld server) {
                cancel(server);
            }
        });
        ServerWorldEvents.UNLOAD.register((server, world) -> cancel(world));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WAVES.values().forEach(waves -> waves.forEach(wave -> wave.finished = true));
            WAVES.clear();
        });
    }

    /**
     * The packet handler: the caster gate ({@link NatsumeService#mayUseFangs}, which checks the Book Fangs cooldown),
     * then {@link NatsumeRules#FANGS_MANA_COST} mana (short: an action-bar line, nothing spent, no cooldown), then the
     * cooldown, the replay record and the wave.
     * 数据包处理：先过施放者门槛（{@link NatsumeService#mayUseFangs}，检查书页尖牙冷却），再扣 {@link NatsumeRules#FANGS_MANA_COST}
     * 点魔力（不足时：动作栏提示，不扣任何东西，不进入冷却），然后设置冷却、写入回放并发出尖牙波。
     */
    public static void cast(ServerPlayerEntity caster) {
        if (!NatsumeService.mayUseFangs(caster)) {
            return;
        }
        if (!WitchPlayerComponent.KEY.get(caster).spendMana(NatsumeRules.FANGS_MANA_COST)) {
            caster.sendMessage(Text.translatable("message.sparkdlc.natsume.book_fangs.no_mana",
                    NatsumeRules.FANGS_MANA_COST), true);
            return;
        }
        ServerWorld world = caster.getServerWorld();
        long now = world.getTime();
        NatsumeComponent.KEY.get(caster).setFangsCooldownReadyTick(now + NatsumeRules.FANGS_COOLDOWN_TICKS);
        NbtCompound replay = new NbtCompound();
        replay.putString("action", "book_fangs");
        GameRecordManager.recordSkillUse(caster, NatsumeRules.ROLE_ID, null, replay);
        startWave(world, caster, now);
    }

    private static void startWave(ServerWorld world, ServerPlayerEntity caster, long now) {
        float yaw = caster.getYaw();
        double radians = yaw * MathHelper.RADIANS_PER_DEGREE;
        // Minecraft's horizontal look vector; the lateral axis is its right-hand perpendicular.
        // Minecraft 的水平视线向量；横向轴是其右手垂线。
        double dirX = -Math.sin(radians);
        double dirZ = Math.cos(radians);
        Wave wave = new Wave(caster.getUuid(), caster.getX(), caster.getY(), caster.getZ(), dirX, dirZ, now);
        for (int row = 0; row < NatsumeRules.FANGS_LENGTH; row++) {
            double forward = row + 1;
            Double rowFloor = null;
            for (int lateral : LATERAL) {
                double x = wave.x + dirX * forward - dirZ * lateral;
                double z = wave.z + dirZ * forward + dirX * lateral;
                Double floor = floorY(world, x, z, wave.y);
                if (floor == null) {
                    continue;
                }
                if (lateral == 0 || rowFloor == null) {
                    rowFloor = floor;
                }
                // Only the middle book plays the bite sound, so a row is one snap, not three.
                // 只有中间的书播放咬合音效，使一排只响一声而非三声。
                NatsumeBookFangEntity.spawn(world, x, floor, z, yaw, NatsumeBookFangEntity.RISE_TICKS + row, caster,
                        lateral == 0);
            }
            wave.rowFloor[row] = rowFloor == null ? wave.y : rowFloor;
        }
        WAVES.computeIfAbsent(world, key -> new ArrayList<>()).add(wave);
    }

    /**
     * The floor a fang stands on at {@code x, z}, like vanilla {@code EvokerEntity.ConjureFangsGoal#conjureFangs}: from
     * one block above her feet downwards, the first block whose top face is a full solid square, standing on it (or on
     * the collision top of a partial block above it); {@link #FLOOR_SEARCH_DEPTH} blocks below her feet at most. Null
     * when there is none: no book there.
     * 在 {@code x, z} 处尖牙所立的地面，同原版 {@code EvokerEntity.ConjureFangsGoal#conjureFangs}：从她脚部上方一格向下，
     * 第一个顶面为完整实心方形的方块，立于其上（或立于其上方非完整方块的碰撞箱顶部）；至多搜索到她脚下
     * {@link #FLOOR_SEARCH_DEPTH} 格。找不到时为 null：该处不放书。
     */
    private static Double floorY(ServerWorld world, double x, double z, double feetY) {
        BlockPos pos = BlockPos.ofFloored(x, feetY + 1.0D, z);
        int lowest = MathHelper.floor(feetY) - FLOOR_SEARCH_DEPTH;
        do {
            BlockPos below = pos.down();
            if (world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) {
                double top = 0.0D;
                if (!world.isAir(pos)) {
                    BlockState state = world.getBlockState(pos);
                    VoxelShape shape = state.getCollisionShape(world, pos);
                    if (!shape.isEmpty()) {
                        top = shape.getMax(Direction.Axis.Y);
                    }
                }
                return pos.getY() + top;
            }
            pos = below;
        } while (pos.getY() >= lowest);
        return null;
    }

    /**
     * End of a world tick: resolves every row whose bite is due, oldest first. Package-private for the game tests.
     * 世界刻结束时：结算所有到期的排，先到先结算。包内可见，供游戏测试调用。
     */
    static void tick(ServerWorld world) {
        List<Wave> waves = WAVES.get(world);
        if (waves == null) {
            return;
        }
        long now = world.getTime();
        // A copy: a kill inside a bite may finalize the round, which cancels (and removes) this world's list.
        // 使用副本：一次咬合中的击杀可能结算对局，从而取消（并移除）本世界的列表。
        for (Wave wave : List.copyOf(waves)) {
            if (now < wave.castTick) {
                // The clock went back (a time command): the wave restarts from now. / 时钟回拨（时间命令）：尖牙波从此刻重新计时。
                wave.castTick = now;
            }
            while (!wave.finished && wave.nextRow < NatsumeRules.FANGS_LENGTH
                    && now >= wave.castTick + FIRST_HIT_DELAY + wave.nextRow) {
                ServerPlayerEntity caster = world.getServer().getPlayerManager().getPlayer(wave.caster);
                if (caster == null || caster.getServerWorld() != world || !NatsumeService.active(caster)
                        || !NatsumeService.isNatsume(caster)) {
                    wave.finished = true;
                    break;
                }
                bite(world, caster, wave, wave.nextRow++);
            }
            if (wave.nextRow >= NatsumeRules.FANGS_LENGTH) {
                wave.finished = true;
            }
        }
        waves.removeIf(wave -> wave.finished);
        if (waves.isEmpty()) {
            WAVES.remove(world, waves);
        }
    }

    private static void cancel(ServerWorld world) {
        List<Wave> waves = WAVES.remove(world);
        if (waves != null) {
            waves.forEach(wave -> wave.finished = true);
        }
    }

    private static void bite(ServerWorld world, ServerPlayerEntity caster, Wave wave, int row) {
        Box reach = new Box(new Vec3d(wave.x, wave.rowFloor[row], wave.z), new Vec3d(wave.x, wave.rowFloor[row], wave.z))
                .expand(NatsumeRules.FANGS_LENGTH + 2.0D, VERTICAL_REACH, NatsumeRules.FANGS_LENGTH + 2.0D);
        SeekerDeviceHits.breakEach(caster, reach, pos -> inRow(wave, row, pos), SeekerBreakSource.NATSUME_FANGS);
        for (ServerPlayerEntity victim : List.copyOf(world.getPlayers())) {
            if (victim == caster || wave.hit.contains(victim.getUuid())) {
                continue;
            }
            if (!inRow(wave, row, victim.getPos()) || !NatsumeService.isFangsVictim(caster, victim)) {
                continue;
            }
            wave.hit.add(victim.getUuid());
            hit(caster, victim);
            if (wave.finished || !NatsumeService.active(caster)) {
                // A kill just ended the round or the caster's turn. / 刚才的击杀结束了对局或施放者的回合。
                return;
            }
        }
    }

    private static boolean inRow(Wave wave, int row, Vec3d pos) {
        double dx = pos.x - wave.x;
        double dz = pos.z - wave.z;
        double forward = dx * wave.dirX + dz * wave.dirZ;
        double lateral = dz * wave.dirX - dx * wave.dirZ;
        return forward >= row + 0.5D && forward < row + 1.5D
                && Math.abs(lateral) <= NatsumeRules.FANGS_HALF_WIDTH
                && Math.abs(pos.y - wave.rowFloor[row]) <= VERTICAL_REACH;
    }

    /**
     * One victim bitten. Where the body-health pool covers the attack ({@code Attacks.landsOnPool}, the one gate of an
     * attack): ONE unarmoured hit of {@link NatsumeRules#FANGS_PART_DAMAGE} points on each leg and foot, credited to
     * her with the death reason {@link NatsumeRules#FANGS_SKILL_ID}; its kill is her own {@code killPlayer} call,
     * handed to {@code Attacks.strike}. In classic mode the fangs deal no damage (and kill nobody). A victim the hit
     * did not kill is then hypnotised for {@link NatsumeRules#FANGS_HYPNOSIS_TICKS} (blindness not kept for the whole
     * window, purple tasks when it runs out) and gets Slowness and Blindness, both without particles, icon shown.
     * 咬中一名受害者。血量池覆盖这次攻击时（{@code Attacks.landsOnPool}，攻击唯一的关口）：一次不经护甲的受击，双腿与双脚各
     * {@link NatsumeRules#FANGS_PART_DAMAGE} 点，记在她名下，死因为 {@link NatsumeRules#FANGS_SKILL_ID}；其击杀是她自己的
     * {@code killPlayer} 调用，交给 {@code Attacks.strike}。经典模式下尖牙不造成伤害（也不杀人）。未被这一击杀死的受害者随后
     * 被催眠 {@link NatsumeRules#FANGS_HYPNOSIS_TICKS}（失明不覆盖整个窗口，窗口结束时获得紫色任务），并获得缓慢与失明，均无粒子、
     * 显示图标。
     */
    private static void hit(ServerPlayerEntity caster, ServerPlayerEntity victim) {
        if (Attacks.landsOnPool(victim, caster, NatsumeRules.FANGS_SKILL_ID)) {
            int[] points = new int[BodyPart.values().length];
            for (BodyPart part : BITTEN_PARTS) {
                points[part.ordinal()] = NatsumeRules.FANGS_PART_DAMAGE;
            }
            Attacks.strike(BodyHit.of(victim, victim.getDamageSources().indirectMagic(caster, caster), caster,
                            NatsumeRules.FANGS_SKILL_ID)
                    .unarmoredOnEachPart(points)
                    .build(), () -> GameFunctions.killPlayer(victim, true, caster, NatsumeRules.FANGS_SKILL_ID));
            if (!GameFunctions.isPlayerPlayingAndAlive(victim)) {
                return;
            }
        }
        NatsumeService.hypnotise(caster, victim, NatsumeRules.FANGS_HYPNOSIS_TICKS, false, true);
        victim.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, NatsumeRules.FANGS_SLOWNESS_TICKS,
                NatsumeRules.FANGS_SLOWNESS_AMPLIFIER, false, false, true), caster);
        victim.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, NatsumeRules.FANGS_BLINDNESS_TICKS,
                0, false, false, true), caster);
    }

    /** One cast's wave: where, which way, when, and who it already bit. / 一次施放的尖牙波：位置、朝向、时间与已咬中者。 */
    private static final class Wave {
        final UUID caster;
        final double x;
        final double y;
        final double z;
        final double dirX;
        final double dirZ;
        final double[] rowFloor = new double[NatsumeRules.FANGS_LENGTH];
        final Set<UUID> hit = new HashSet<>();
        long castTick;
        int nextRow;
        boolean finished;

        Wave(UUID caster, double x, double y, double z, double dirX, double dirZ, long castTick) {
            this.caster = caster;
            this.x = x;
            this.y = y;
            this.z = z;
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.castTick = castTick;
        }
    }
}
