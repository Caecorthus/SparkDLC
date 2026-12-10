package dev.caecorthus.sparkdlc.trait.civilian.laststand;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModEffects;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Final Moment's shield for each Loose End (owner 2026-12-04, one fixed Iron Man layer before), through the real
 * trigger {@link LastStandFinalMomentService#triggerFinalMomentIfEligible} on real server players in a faked running
 * round: one layer for up to five living round players, two for six to eight, three from nine on. The Loose End
 * counts; a dead player and a settlement-excluded one (the Black Raven) do not. The first layer is NoellesRoles' Iron
 * Man buff, the rest round-long whiskey levels; a Loose End who already has Iron Man gets every layer as whiskey, and
 * whiskey already there is stacked on. Only the Loose Ends are shielded, and their loadout carries Second Strike.
 * 终局时刻给每名亡命徒的护盾（所有者 2026-12-04；此前固定一层铁人），在伪造的进行中对局里，对真实服务端玩家走真实触发入口
 * {@link LastStandFinalMomentService#triggerFinalMomentIfEligible}：存活本局玩家 5 人及以下 1 层、6–8 人 2 层、9 人及以上
 * 3 层。亡命徒本人计入，死亡玩家与结算排除玩家（黑羽鸦）不计。第一层是 NoellesRoles 的铁人增益，其余为整局有效的威士忌层；
 * 已有铁人的亡命徒全部以威士忌获得，已有的威士忌在其上叠加。只有亡命徒获得护盾，且其词条组合带有二次打击。
 *
 * <p>The Last Stand trigger itself (a fake death and a revive over many ticks) is not driven: the Final Moment reads
 * its round record, {@code TraitWorldComponent.markLastStandTriggered}, which each test writes for its Last Stand
 * players.</p>
 * <p>背水一战本身的触发（跨越多个 tick 的假死与复活）不在此驱动：终局时刻读取的是它的回合记录
 * {@code TraitWorldComponent.markLastStandTriggered}，每个测试为自己的背水一战玩家写入该记录。</p>
 */
public final class LastStandFinalMomentShieldGameTest implements FabricGameTest {

    /**
     * Five living round players (the Last Stand player and four killers) give one layer, Iron Man alone; a dead killer
     * and a living Black Raven sit at the table and are not counted.
     * 五名存活本局玩家（背水一战玩家与四名杀手）给一层，仅铁人；一名死亡杀手与一名存活黑羽鸦在场但不计入。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void upToFiveLivingPlayersGiveOneLayer(TestContext context) {
        try (Table table = new Table(context, "five")) {
            ServerPlayerEntity looseEnd = table.lastStand("last_stand");
            List<ServerPlayerEntity> killers = table.killers(5);
            table.dead(killers.get(4));
            ServerPlayerEntity raven = table.join("raven", SparkDlcRoles.blackRaven());
            table.trigger();
            table.checkLooseEnd(looseEnd, 0, "five living, a dead killer and the Black Raven");
            table.checkUnshielded(killers);
            table.checkUnshielded(List.of(raven));
        }
        context.complete();
    }

    /**
     * Six and eight living round players give two layers: Iron Man and one round-long whiskey level.
     * 六名与八名存活本局玩家给两层：铁人加一层整局威士忌。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sixToEightLivingPlayersGiveTwoLayers(TestContext context) {
        for (int killerCount : new int[]{5, 7}) {
            try (Table table = new Table(context, "two_" + killerCount)) {
                ServerPlayerEntity looseEnd = table.lastStand("last_stand");
                List<ServerPlayerEntity> killers = table.killers(killerCount);
                table.trigger();
                table.checkLooseEnd(looseEnd, 1, (killerCount + 1) + " living");
                table.checkUnshielded(killers);
            }
        }
        context.complete();
    }

    /**
     * Nine living round players give each of the two Loose Ends three layers, Iron Man and two whiskey levels; twelve
     * still give three, the most there is.
     * 九名存活本局玩家给两名亡命徒每人三层：铁人加两层威士忌；十二名仍为三层，即上限。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void nineLivingPlayersOrMoreGiveThreeLayers(TestContext context) {
        try (Table table = new Table(context, "nine")) {
            ServerPlayerEntity first = table.lastStand("first");
            ServerPlayerEntity second = table.lastStand("second");
            List<ServerPlayerEntity> killers = table.killers(7);
            table.trigger();
            table.checkLooseEnd(first, 2, "nine living, the first Loose End");
            table.checkLooseEnd(second, 2, "nine living, the second Loose End");
            table.checkUnshielded(killers);
        }
        try (Table table = new Table(context, "twelve")) {
            ServerPlayerEntity looseEnd = table.lastStand("last_stand");
            List<ServerPlayerEntity> killers = table.killers(11);
            table.trigger();
            table.checkLooseEnd(looseEnd, 2, "twelve living");
            table.checkUnshielded(killers);
        }
        context.complete();
    }

    /**
     * Layers are added to what a Loose End already carries (six living, two layers each): one who already has Iron Man
     * gets both as whiskey, so the buff it had does not swallow one; one who already has a whiskey level gets Iron Man
     * and one more level, the whole stack round-long.
     * 层数加在亡命徒已有的护盾之上（六名存活，每人两层）：已有铁人的亡命徒两层都以威士忌获得，原有的增益不会吞掉其中一层；
     * 已有一层威士忌的亡命徒获得铁人与再一层威士忌，整叠变为整局有效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void layersAreAddedToTheShieldsALooseEndAlreadyHas(TestContext context) {
        try (Table table = new Table(context, "armoured")) {
            ServerPlayerEntity ironClad = table.lastStand("iron_man");
            IronManPlayerComponent.KEY.get(ironClad).applyBuff();
            ServerPlayerEntity tipsy = table.lastStand("whiskey");
            tipsy.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0));
            List<ServerPlayerEntity> killers = table.killers(4);
            table.trigger();
            table.checkLooseEnd(ironClad, 2, "a Loose End who had Iron Man");
            table.checkLooseEnd(tipsy, 2, "a Loose End who had one whiskey level");
            table.checkUnshielded(killers);
        }
        context.complete();
    }

    /**
     * A Final Moment that begins inside a running time stop lets its Loose End move at once (owner 2026-12-09: the
     * Final-Moment Loose End moves in every time stop, and the Final Moment is always top priority): mover rules are
     * asked only when a stop starts, so the trigger grants the movement itself. Nobody else is let go.
     * 在时停期间开始的终局时刻会立刻放行其亡命徒（所有者 2026-12-09：终局亡命徒在任何时停中都能行动，终局时刻始终最优先）：
     * 可行动规则只在时停开始时询问，因此由触发入口自己放行。其他人不会被放行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFinalMomentBeginningInATimeStopLetsItsLooseEndMove(TestContext context) {
        try (Table table = new Table(context, "time_stop")) {
            ServerPlayerEntity looseEnd = table.lastStand("last_stand");
            List<ServerPlayerEntity> killers = table.killers(4);
            ServerPlayerEntity owner = killers.get(0);
            boolean tickFrozenBefore = table.world.getServer().getTickManager().isFrozen();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            try {
                check(TimeStops.start(owner, 200, Text.literal("The World")), "a killer stops time");
                check(TimeStops.isFrozen(looseEnd) && !TimeStops.isFrozen(owner) && TimeStops.isFrozen(killers.get(1)),
                        "before the moment the Last Stand player is frozen like everyone but the owner");
                table.trigger();
                check(TimeStops.isActive(owner), "the time stop goes on through the Final Moment's start");
                check(!TimeStops.isFrozen(looseEnd), "the Final Moment Loose End moves at once");
                check(TimeStops.isFrozen(killers.get(1)) && TimeStops.isFrozen(killers.get(2)) && !TimeStops.isFrozen(owner),
                        "nobody else is let go, and the owner still moves");
            } finally {
                TimeStopService.endOn(table.world.getServer());
                table.world.getServer().getTickManager().setFrozen(tickFrozenBefore);
            }
        }
        context.complete();
    }

    // ---- Harness ----

    /**
     * A faked running round of fresh online players at one table. {@link #close} resets every player (Wathe's
     * {@code ResetPlayer}, as at a round's end), takes them out of the round and the world, and puts back the round
     * status and clock; the world's trait round state is cleared, as the next round's start does for a world without a
     * running round.
     * 一桌由新的在线玩家组成的伪造进行中对局。{@link #close} 重置每名玩家（如回合结束时的 Wathe {@code ResetPlayer}），将其移出
     * 对局与世界，并恢复回合状态与计时；世界的词条回合状态会被清除，与下一局开始时对没有进行中对局的世界所做的一样。
     */
    private static final class Table implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final TraitWorldComponent traits;
        private final TestContext context;
        private final String name;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final int timeBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> players = new ArrayList<>();

        Table(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            traits = TraitWorldComponent.KEY.get(world);
            clock = GameTimeComponent.KEY.get(world);
            online = onlinePlayers(world);
            statusBefore = game.getGameStatus();
            timeBefore = clock.getTime();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            check(!traits.isFinalMomentActive() && !LastStandService.hasAnyTriggeredThisRound(world),
                    "no Last Stand or Final Moment is left from another round");
        }

        /** A new online player at the table with {@code role}. / 桌上一名身份为 {@code role} 的新在线玩家。 */
        ServerPlayerEntity join(String who, Role role) {
            UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-final-moment-" + name + "-" + who)
                    .getBytes(StandardCharsets.UTF_8));
            ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                    new GameProfile(uuid, name + "_" + who), SyncedClientOptions.createDefault());
            new DeafNetworkHandler(player);
            int seat = players.size();
            player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1 + seat % 4, 2, 1 + seat / 4))));
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(uuid, player);
            game.addRole(player, role);
            players.add(player);
            return player;
        }

        /**
         * A civilian holding Last Stand whose Last Stand has triggered this round, as the round record says.
         * 一名持有背水一战且本局背水一战已触发（按回合记录）的平民。
         */
        ServerPlayerEntity lastStand(String who) {
            ServerPlayerEntity player = join(who, WatheRoles.CIVILIAN);
            TraitPlayerComponent.KEY.get(player).setActiveTraits(List.of(LastStandTrait.ID),
                    TraitAssignmentReason.INTERNAL);
            traits.markLastStandTriggered(player.getUuid());
            return player;
        }

        List<ServerPlayerEntity> killers(int count) {
            List<ServerPlayerEntity> killers = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                killers.add(join("killer_" + i, WatheRoles.KILLER));
            }
            return killers;
        }

        void dead(ServerPlayerEntity player) {
            game.markPlayerDead(player.getUuid());
        }

        /** Starts the round and the Final Moment through its real trigger. / 开始对局，并经真实触发入口开始终局时刻。 */
        void trigger() {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (UUID uuid : game.getAllPlayers()) {
                check(!(world.getPlayerByUuid(uuid) instanceof ServerPlayerEntity other) || players.contains(other),
                        "only this table's players take part in the round: " + uuid);
            }
            check(LastStandFinalMomentService.triggerFinalMomentIfEligible(world, game, GameFunctions.WinStatus.NONE),
                    name + ": the Final Moment starts");
            check(traits.isFinalMomentActive(), name + ": the Final Moment is active");
        }

        /**
         * {@code player} was converted into the Final Moment Loose End, holds Second Strike, and carries Iron Man and
         * exactly {@code whiskey} round-long whiskey levels.
         * {@code player} 已转为终局亡命徒、持有二次打击，带有铁人且恰有 {@code whiskey} 层整局威士忌。
         */
        void checkLooseEnd(ServerPlayerEntity player, int whiskey, String what) {
            check(game.getRole(player) == WatheRoles.LOOSE_END
                    && LastStandFinalMomentService.isFinalMomentLooseEnd(player), what + ": converted into the Loose End");
            check(TraitPlayerComponent.KEY.get(player).hasActiveTrait(KillerTraits.SECOND_STRIKE),
                    what + ": the Loose End holds Second Strike");
            check(IronManPlayerComponent.KEY.get(player).hasBuff(), what + ": Iron Man is up");
            check(whiskeyLayers(player) == whiskey,
                    what + ": expected " + whiskey + " whiskey levels but found " + whiskeyLayers(player));
            StatusEffectInstance stack = player.getStatusEffect(ModEffects.WHISKEY_SHIELD);
            check(stack == null || stack.isInfinite(), what + ": the whiskey lasts the round");
        }

        /** Players the moment did not convert: no Loose End, no shield. / 未被转换的玩家：不是亡命徒，没有护盾。 */
        void checkUnshielded(List<ServerPlayerEntity> others) {
            for (ServerPlayerEntity player : others) {
                check(!LastStandFinalMomentService.isFinalMomentLooseEnd(player)
                                && game.getRole(player) != WatheRoles.LOOSE_END,
                        player.getNameForScoreboard() + " is not converted");
                check(!IronManPlayerComponent.KEY.get(player).hasBuff() && whiskeyLayers(player) == 0,
                        player.getNameForScoreboard() + " gets no shield");
            }
        }

        @Override
        public void close() {
            for (ServerPlayerEntity player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                online.remove(uuid, player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            traits.clearRoundState();
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    private static int whiskeyLayers(ServerPlayerEntity player) {
        StatusEffectInstance whiskey = player.getStatusEffect(ModEffects.WHISKEY_SHIELD);
        return whiskey == null ? 0 : whiskey.getAmplifier() + 1;
    }

    /** The player manager's online players, so lookups by UUID find the table. / 玩家管理器的在线玩家表。 */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("the player manager has no player map: " + failure);
        }
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
