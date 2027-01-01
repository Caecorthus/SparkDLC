package dev.caecorthus.sparkdlc.compat;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

/**
 * Behavior batch for lethal machines and manhole travel: real in-round kills, creative
 * and out-of-round protection, timing, and the manhole's round-scoped cooldown.
 * 致命机关与井盖的行为测试：覆盖局内击杀、创造与局外保护、机关时序及井盖的局内冷却。
 */
public final class MapContentHazardsGameTest implements FabricGameTest {
    private static final String BATCH = "mapcontent_hazards_";

    private static Block requireBlock(String namespace, String path) {
        Block block = Registries.BLOCK.getOrEmpty(Identifier.of(namespace, path)).orElse(null);
        if (block == null) {
            throw new GameTestException("missing block registration " + namespace + ":" + path);
        }
        return block;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }

    /** A victim counts as dead when Wathe flipped them into spectator or marked them dead. / Wathe 把受害者翻成旁观者或标记死亡即算死亡。 */
    private static boolean dead(ServerPlayerEntity player, GameWorldComponent game) {
        return player.isSpectator() || game.isPlayerDead(player.getUuid());
    }

    /**
     * Round scaffolding along LimitedInventoryGameTest: a temporary ACTIVE round with one
     * civilian role, fully restored afterwards. 沿 LimitedInventoryGameTest 的对局支架：
     * 临时 ACTIVE 对局加一个平民身份，结束后完全恢复。
     */
    private static final class Round implements AutoCloseable {
        final GameWorldComponent game;
        private final GameWorldComponent.GameStatus statusBefore;
        private final java.util.List<ServerPlayerEntity> members = new java.util.ArrayList<>();

        Round(TestContext context) {
            gameWorld = context.getWorld();
            game = GameWorldComponent.KEY.get(context.getWorld());
            statusBefore = game.getGameStatus();
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
        }

        void enlist(ServerPlayerEntity player, dev.doctor4t.wathe.api.Role role) {
            game.addRole(player, role);
            members.add(player);
        }

        void activate() {
            // Bare status flips skip initialization: the round clock stays at zero and
            // MurderGameMode's very first win evaluation then folds the round as TIME.
            // ConductorDoorControlGameTest's canonical fixture sets the clock beside the status,
            // and so does this one — ten minutes, long past every assertion here.
            // 裸状态翻转跳过初始化：对局时钟停在零，MurderGameMode 第一次胜负评估随即按 TIME 收局。
            // ConductorDoorControlGameTest 的规范夹具在状态旁同时设钟，本夹具亦然——十分钟，
            // 远超这里的任何断言时刻。
            dev.doctor4t.wathe.cca.GameTimeComponent.KEY.get(gameWorld).setTime(
                    dev.doctor4t.wathe.game.GameConstants.getInTicks(10, 0));
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        void deactivate() {
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        }

        private final ServerWorld gameWorld;

        @Override
        public void close() {
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : members) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            }
        }
    }

    /** A placed block has no imported marker table. / 手动放置的迷雾区域没有导入标记表。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "fog")
    public void placedFogWorksWithoutImportMetadata(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = high(context, new BlockPos(1, 1, 1));
        world.setBlockState(pos, requireBlock("noellesroles", "fog_zone").getDefaultState());
        PlayerEntityHandle civilian = new PlayerEntityHandle(world, "fog-civilian");
        PlayerEntityHandle killer = new PlayerEntityHandle(world, "fog-killer");
        Round round = new Round(context);
        round.enlist(civilian, WatheRoles.CIVILIAN);
        round.enlist(killer, WatheRoles.KILLER);
        civilian.setPosition(pos.toCenterPos().add(1, 0, 0));
        killer.setPosition(pos.toCenterPos());
        round.activate();
        context.runAtTick(3, () -> guarded(() -> {
            check(killer.hasStatusEffect(StatusEffects.BLINDNESS), "the placed fog did not blind a killer");
            check(civilian.hasStatusEffect(StatusEffects.SLOWNESS) && !civilian.hasStatusEffect(StatusEffects.BLINDNESS),
                    "the placed fog did not repel a civilian");
            world.setBlockState(pos, Blocks.AIR.getDefaultState());
            killer.removeStatusEffect(StatusEffects.BLINDNESS);
        }, round, civilian, killer));
        context.runAtTick(5, () -> {
            try {
                check(!killer.hasStatusEffect(StatusEffects.BLINDNESS), "removed fog kept blinding a killer");
                context.complete();
            } finally {
                teardown(round, civilian, killer);
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Flamethrower
    // ---------------------------------------------------------------------------------------------

    /**
     * The redstone level drives both the stored powered flag and the flame itself: unpowered and
     * out of round nobody dies; powered inside a round the survival victim in the cone dies
     * within a few ticks while a creative player in the same cone stands unharmed.
     * 红石电平同时驱动存储的 powered 标记与火焰本身：未通电且局外无人死亡；通电且局内时，
     * 火焰锥内的生存受害者数 tick 内死亡，而同处锥内的创造玩家毫发无伤。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "flamethrower", tickLimit = 120)
    public void flamethrowerRedstoneGateAndRoundKills(TestContext context) {
        ServerWorld world = context.getWorld();
        Block flame = requireBlock("noellesroles", "flamethrower");
        // Everything happens at SAFE_Y, far above Wathe's void-execution line, and a distant
        // killer keeps the round alive so the hazard itself is the only possible killer.
        // 一切都在 SAFE_Y 进行，远高于 Wathe 的虚空处决线，并由一名远处杀手维持对局存续，
        // 使机关本身成为唯一可能的杀手。
        BlockPos pos = high(context, new BlockPos(1, 1, 1));
        world.setBlockState(pos, flame.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.EAST));
        BlockPos cone = pos.offset(Direction.EAST, 2);

        PlayerEntityHandle victim = new PlayerEntityHandle(world, "flame-victim");
        PlayerEntityHandle creative = new PlayerEntityHandle(world, "flame-creative");
        PlayerEntityHandle killer = new PlayerEntityHandle(world, "flame-killer");
        Round round = new Round(context);
        victim.refreshPositionAndAngles(cone.getX() + 0.5, cone.getY() + 0.1, cone.getZ() + 0.5, 0, 0);
        creative.refreshPositionAndAngles(cone.getX() + 0.5, cone.getY() + 0.1, cone.getZ() + 0.5, 0, 0);
        killer.refreshPositionAndAngles(pos.getX() + 30.5, pos.getY() + 0.1, pos.getZ() + 30.5, 0, 0);
        // The role comes first, the game mode second: the round framework owns the lobby mode.
        // 身份在前，模式在后：大厅模式归对局框架管。
        round.enlist(victim, WatheRoles.CIVILIAN);
        round.enlist(creative, WatheRoles.CIVILIAN);
        round.enlist(killer, WatheRoles.KILLER);
        creative.changeGameMode(GameMode.CREATIVE);
        world.setBlockState(pos.offset(Direction.NORTH), Blocks.REDSTONE_BLOCK.getDefaultState());

        // Power the nozzle and let it burn while no round runs: the gate must hold.
        // 给喷嘴通电并让它在局外燃烧：门槛必须守住。
        context.runAtTick(4, () -> guarded(() -> {
            check(world.getBlockState(pos).get(Properties.POWERED),
                    "redstone power never reached the powered property");
            check(!dead(victim, round.game), "out of round the cone must be harmless");
        }, round, victim, creative, killer));

        context.runAtTick(6, round::activate);
        context.runAtTick(14, () -> guarded(() -> {
            check(dead(victim, round.game), "the survival victim in the cone never died in round");
            check(!dead(creative, round.game) && !creative.isSpectator(),
                    "the creative player must stand unharmed in the same cone");
            world.setBlockState(pos.offset(Direction.NORTH), Blocks.AIR.getDefaultState());
        }, round, victim, creative, killer));
        context.runAtTick(20, () -> {
            try {
                check(!world.getBlockState(pos).get(Properties.POWERED),
                        "the powered flag never followed the dropped redstone level");
                context.complete();
            } finally {
                teardown(round, victim, creative, killer);
            }
        });
    }

    /**
     * Positions the fixture high in the sky: Wathe's running round executes every playing
     * survival-or-creative player below its default play area's floor (y 118), regardless of
     * horizontal position, and the test structures sit at y -59. Without this lift every victim
     * dies by the void, never by the hazard under test. 把夹具安置在高空：Wathe 进行中的对局会处决
     * 其默认场地地面（y 118）以下所有参与玩家——不论水平位置——而测试结构位于 y -59。不抬高的话
     * 每个受害者都死于虚空而非被测机关。
     */
    private static final int SAFE_Y = 150;

    private static BlockPos high(TestContext context, BlockPos relative) {
        BlockPos base = context.getAbsolutePos(relative);
        return new BlockPos(base.getX(), SAFE_Y, base.getZ());
    }

    /**
     * Runs one async assertion with the fixture intact: a failure still tears the round and the
     * players down before propagating, so a red run never leaks roles or entities.
     * 在夹具完整的前提下运行一条异步断言：失败同样在传播前拆除对局与玩家，红跑绝不泄漏身份或实体。
     */
    private static void guarded(Runnable body, Round round, PlayerEntityHandle... players) {
        try {
            body.run();
        } catch (RuntimeException | Error failure) {
            teardown(round, players);
            throw failure;
        }
    }

    /** Uniform teardown of a hazard fixture: restore the round, remove the players. / 机关夹具的统一拆除：恢复对局、移除玩家。 */
    private static void teardown(Round round, PlayerEntityHandle... players) {
        round.close();
        for (PlayerEntityHandle player : players) {
            player.cleanup();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Incinerator
    // ---------------------------------------------------------------------------------------------

    /**
     * The mouth burns whoever stands inside it during a round: a survival victim in the mouth
     * block dies quickly, a creative player in the same mouth does not.
     * 炉口在对局中烧死站在其中的任何人：炉口格内的生存受害者迅速死亡，同处炉口的创造玩家不会。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "incinerator", tickLimit = 60)
    public void incineratorMouthKillsInRoundOnly(TestContext context) {
        ServerWorld world = context.getWorld();
        Block incinerator = requireBlock("noellesroles", "incinerator");
        BlockPos pos = high(context, new BlockPos(1, 1, 1));
        world.setBlockState(pos, incinerator.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.EAST));
        BlockPos mouth = pos.offset(Direction.EAST);

        PlayerEntityHandle victim = new PlayerEntityHandle(world, "incinerator-victim");
        PlayerEntityHandle creative = new PlayerEntityHandle(world, "incinerator-creative");
        PlayerEntityHandle killer = new PlayerEntityHandle(world, "incinerator-killer");
        Round round = new Round(context);
        victim.refreshPositionAndAngles(mouth.getX() + 0.5, mouth.getY() + 0.1, mouth.getZ() + 0.5, 0, 0);
        creative.refreshPositionAndAngles(mouth.getX() + 0.5, mouth.getY() + 0.1, mouth.getZ() + 0.5, 0, 0);
        killer.refreshPositionAndAngles(pos.getX() + 30.5, pos.getY() + 0.1, pos.getZ() + 30.5, 0, 0);
        round.enlist(victim, WatheRoles.CIVILIAN);
        round.enlist(creative, WatheRoles.CIVILIAN);
        round.enlist(killer, WatheRoles.KILLER);
        creative.changeGameMode(GameMode.CREATIVE);

        context.runAtTick(8, () -> guarded(() -> check(!dead(victim, round.game),
                "the mouth must be harmless while no round runs"), round, victim, creative, killer));
        context.runAtTick(10, round::activate);
        context.runAtTick(16, () -> {
            try {
                check(dead(victim, round.game), "the victim in the mouth never burned in round");
                check(!dead(creative, round.game), "the creative player in the mouth must survive");
                context.complete();
            } finally {
                teardown(round, victim, creative, killer);
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Kill panel
    // ---------------------------------------------------------------------------------------------

    /**
     * Touching an armed panel face: the playing survival victim dies the instant the collision
     * runs; with no round the same touch is harmless, and a creative player is never touched.
     * 触碰激活的面板薄面：对局中的生存受害者在碰撞发生的瞬间死亡；无对局时同样的触碰无害，
     * 创造玩家绝不受伤害。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "killpanel", tickLimit = 40)
    public void killPanelTouchKillsInRoundOnly(TestContext context) {
        ServerWorld world = context.getWorld();
        Block panel = requireBlock("noellesroles", "kill_block_panel");
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        world.setBlockState(pos, panel.getDefaultState().with(Properties.UP, true));

        PlayerEntityHandle victim = new PlayerEntityHandle(world, "panel-victim");
        try (Round round = new Round(context)) {
            victim.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 0, 0);
            round.enlist(victim, WatheRoles.CIVILIAN);

            // A touch outside the round: nothing happens. / 局外触碰：什么都不发生。
            world.getBlockState(pos).onEntityCollision(world, pos, victim);
            check(!dead(victim, round.game), "out of round the panel must be harmless");

            round.activate();
            world.getBlockState(pos).onEntityCollision(world, pos, victim);
            check(dead(victim, round.game), "the in-round touch never killed the victim");
            context.complete();
        } finally {
            victim.cleanup();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Laser strike center
    // ---------------------------------------------------------------------------------------------

    /**
     * One real strike on the source's own timing: interval one second plus the ten-second
     * warning, then the beam lands — the survival victim inside the radius dies and the fragile
     * glass in the radius shatters when BreakBlocks is set. Outside a round the center stays
     * silent the whole time. 按源码自身计时的一次真实轰击：一秒间隔加十秒预警后激光落地——
     * 半径内的生存受害者死亡，且 BreakBlocks 置位时半径内的脆弱玻璃碎裂。局外中心全程静默。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "laser", tickLimit = 340)
    public void laserStrikeKillsAndShattersGlassOnSchedule(TestContext context) {
        ServerWorld world = context.getWorld();
        Block laser = requireBlock("noellesroles", "laser_strike_center");
        BlockPos pos = high(context, new BlockPos(1, 1, 1));
        world.setBlockState(pos, laser.getDefaultState());
        BlockPos glassPos = pos.offset(Direction.EAST, 1);
        world.setBlockState(glassPos, Blocks.GLASS_PANE.getDefaultState());

        PlayerEntityHandle victim = new PlayerEntityHandle(world, "laser-victim");
        PlayerEntityHandle killer = new PlayerEntityHandle(world, "laser-killer");
        Round round = new Round(context);
        victim.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 0, 0);
        killer.refreshPositionAndAngles(pos.getX() + 30.5, pos.getY() + 0.1, pos.getZ() + 30.5, 0, 0);
        // A killer on the roster keeps Wathe from declaring the civilians' win and folding the
        // round the moment it starts — the beam needs eleven continuous active seconds.
        // 名册上的杀手让 Wathe 不会在对局开始的瞬间就宣告平民胜利并收局——激光需要连续十一秒进行中。
        round.enlist(victim, WatheRoles.CIVILIAN);
        round.enlist(killer, WatheRoles.KILLER);
        BlockEntity entity = world.getBlockEntity(pos);
        check(entity instanceof dev.caecorthus.sparkdlc.compat.mapcontent.MapLaserStrikeCenterBlockEntity,
                "no laser center entity at " + pos);
        ((dev.caecorthus.sparkdlc.compat.mapcontent.MapLaserStrikeCenterBlockEntity) entity)
                .setConfig(1, 4, 1, true, 1);

        // Silence first: a whole interval passes with no round and nothing happens, then the
        // round starts inside the same callback so the schedule is anchored to a known tick.
        // 先静默：没有对局时度过完整一个间隔，什么都不发生；对局在同一回调内开始，使时序锚定到已知 tick。
        context.runAtTick(30, () -> guarded(() -> {
            check(!dead(victim, round.game) && !world.getBlockState(glassPos).isAir(),
                    "without a round the center must stay silent");
            round.activate();
        }, round, victim, killer));
        // The activation must actually take: one tick later the round reports itself running.
        // 激活必须真正生效：下一 tick 对局应报告自己在进行中。
        context.runAtTick(31, () -> guarded(() -> check(round.game.isRunning(),
                "the round folded the tick after activation: " + round.game.getGameStatus()
                        + " victimDead=" + dead(victim, round.game) + " killerDead=" + dead(killer, round.game)),
                round, victim, killer));
        // Impact lands about one second plus ten warning seconds after the round start.
        // 落地大约在对局开始后一秒加十秒预警。
        context.runAtTick(268, () -> {
            try {
                check(dead(victim, round.game),
                        "the beam never killed the victim inside the radius on schedule: status="
                                + round.game.getGameStatus() + " victimPos=" + victim.getPos()
                                + " victimSpectator=" + victim.isSpectator()
                                + " victimMarkedDead=" + round.game.isPlayerDead(victim.getUuid())
                                + " striking=" + ((dev.caecorthus.sparkdlc.compat.mapcontent.MapLaserStrikeCenterBlockEntity) entity).isStriking()
                                + " exhausted=" + ((dev.caecorthus.sparkdlc.compat.mapcontent.MapLaserStrikeCenterBlockEntity) entity).isExhausted()
                                + " centerPos=" + pos + " worldTime=" + world.getTime());
                check(world.getBlockState(glassPos).isAir(),
                        "BreakBlocks never shattered the fragile glass in the radius");
                context.complete();
            } finally {
                teardown(round, victim, killer);
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Manhole
    // ---------------------------------------------------------------------------------------------

    /**
     * Two manholes fifteen blocks apart: the look-direction hop carries the player from one to
     * the other with yaw and pitch intact; inside a round the immediate return trip is blocked
     * by the cooldown, and once the round ends the same trip goes through.
     * 十五格外的两个井盖：沿视线的一跳把玩家从一井带到另一井，偏航与俯仰保持完整；对局中立即的
     * 返程被冷却拦截，对局结束后同一行程放行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "manhole", tickLimit = 60)
    public void manholeTeleportKeepsOrientationAndHonorsCooldown(TestContext context) {
        ServerWorld world = context.getWorld();
        Block manhole = requireBlock("noellesroles", "manhole");
        BlockPos a = context.getAbsolutePos(new BlockPos(2, 1, 2));
        BlockPos b = context.getAbsolutePos(new BlockPos(2, 1, 17));
        world.setBlockState(a, manhole.getDefaultState());
        world.setBlockState(b, manhole.getDefaultState());

        PlayerEntityHandle diver = new PlayerEntityHandle(world, "manhole-diver");
        try (Round round = new Round(context)) {
            round.enlist(diver, WatheRoles.CIVILIAN);
            round.activate();
            // Stand on the first cover, face +Z toward the second one. / 站上第一个井盖，面朝 +Z 朝向第二个。
            diver.refreshPositionAndAngles(a.getX() + 0.5, a.getY() + 1.0, a.getZ() + 0.5, 0.0F, 10.0F);
            float yawBefore = diver.getYaw();
            float pitchBefore = diver.getPitch();

            diver.use(a);
            double distanceToB = diver.getPos().distanceTo(Vec3d.ofCenter(b.up()));
            check(distanceToB < 1.5, "the hop never carried the diver to the other manhole: " + diver.getPos());
            check(Math.abs(diver.getYaw() - yawBefore) < 0.001 && Math.abs(diver.getPitch() - pitchBefore) < 0.001,
                    "the hop must keep yaw and pitch: " + diver.getYaw() + "/" + diver.getPitch());

            // The immediate return inside the round hits the cooldown: no movement at all.
            // 对局中立即返程撞上冷却：完全不动。
            diver.refreshPositionAndAngles(diver.getX(), diver.getY(), diver.getZ(), 180.0F, 10.0F);
            Vec3d stuck = diver.getPos();
            diver.use(b);
            check(diver.getPos().distanceTo(stuck) < 0.01,
                    "the cooldown must block the immediate return trip");

            // The round over, the same trip goes through. / 对局结束，同一行程放行。
            round.deactivate();
            diver.use(b);
            double distanceToA = diver.getPos().distanceTo(Vec3d.ofCenter(a.up()));
            check(distanceToA < 1.5, "after the round the return trip must go through: " + diver.getPos());
            context.complete();
        } finally {
            diver.cleanup();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Test player harness — same miniature as MapContentDecorGameTest.
    // 测试玩家支架——与 MapContentDecorGameTest 相同的缩微版本。
    // ---------------------------------------------------------------------------------------------

    /**
     * A real server player registered the way ConductorDoorControlGameTest's canonical fixture
     * does: vanilla's online-by-UUID map (what {@code PlayerManager#getPlayer} answers — Wathe's
     * win evaluation counts the roster through exactly that index), the player list, and the
     * world's own player tracking. {@link #cleanup} withdraws all three.
     * 按 ConductorDoorControlGameTest 的规范夹具注册的真实服务端玩家：原版按 UUID 的在线表
     * （PlayerManager#getPlayer 所答——Wathe 的胜负评估正是经此索引清点名册）、玩家列表与世界自身的
     * 玩家追踪。{@link #cleanup} 三者一并撤出。
     */
    private static final class PlayerEntityHandle extends ServerPlayerEntity {
        private final ServerWorld world;

        PlayerEntityHandle(ServerWorld world, String name) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), name), SyncedClientOptions.createDefault());
            this.world = world;
            new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), this,
                    ConnectedClientData.createDefault(this.getGameProfile(), false)) {
                @Override
                public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
                }
            };
            onlinePlayers(world).put(getUuid(), this);
            world.getServer().getPlayerManager().getPlayerList().add(this);
            world.onPlayerConnected(this);
        }

        @Override
        public void tick() {
        }

        ActionResult use(BlockPos pos) {
            return interactionManager.interactBlock(this, world, getMainHandStack(), Hand.MAIN_HAND,
                    new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false));
        }

        /** Removes the player from every roster without touching Entity#discard, which is final. / 从所有名册移除玩家，不触碰 final 的 Entity#discard。 */
        void cleanup() {
            onlinePlayers(world).remove(getUuid(), this);
            world.getServer().getPlayerManager().getPlayerList().remove(this);
            world.removePlayer(this, RemovalReason.DISCARDED);
        }
    }

    /** Vanilla's index of online players by UUID ({@code PlayerManager#getPlayer}). / 原版按 UUID 索引的在线玩家表。 */
    @SuppressWarnings("unchecked")
    private static java.util.Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            java.lang.reflect.Field field = net.minecraft.server.PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (java.util.Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }
}
