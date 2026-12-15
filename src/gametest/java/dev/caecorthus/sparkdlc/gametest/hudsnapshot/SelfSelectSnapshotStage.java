package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Mate;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectFlowAccess;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectSnapshotAccess;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

/**
 * Server half of the self-select scenes ({@link SelfSelectSnapshotScene}): the stand-in players of the table, a real
 * opening over them and the local player, and its steps. Every method runs on the server thread.
 *
 * <p>The opening is the mod's own ({@link SelfSelectSnapshotAccess}): dealt by hand like a game test's, opened by the
 * service, picked in through the server's pick handler, talked in through its chat and emote handlers (so every line
 * reaches the client as a real packet), and closed by the real lottery. It runs on top of the harness's fake
 * murder round, which the black opening screen covers and which stays as it is; Wathe attempts no start here, so
 * {@link #tick} does a held attempt's part every tick and the clock stands still where the scene put it (13 s left to
 * choose, 7 s left to read).</p>
 *
 * <p>A scene goes in two steps, each asked for by the client once it has seen the one before. {@link #stage} spawns
 * the stand-ins (Fabric fake players with a tab entry, as a spectator case's), deals, opens and makes the stand-ins'
 * picks. {@link #act} follows when the screen is open and the client has pressed its keys: the local player's pick
 * when the server makes it, the chat lines, the lottery. Then {@link #tick} seals the scene: once everything asked
 * for has happened (a pick by Enter has arrived from the client), it moves the clock by one tick. That sync travels
 * after the staged lines. The client also waits for the echo of a signal it sent from the keyboard.
 * {@link #shown} is what the board would send the local player now, for the client to compare its own copy with.</p>
 *
 * 自选场景（{@link SelfSelectSnapshotScene}）的服务端部分：桌上的替身玩家、在他们与本地玩家之上运行的一次真实开局阶段，以及它的
 * 各个步骤。所有方法都在服务器线程上运行。
 *
 * <p>开局阶段是模组自己的（{@link SelfSelectSnapshotAccess}）：像游戏测试那样手工发牌，由服务打开，选择经由服务端的选择处理进入，
 * 文字和表情经由对应的处理入口进入（因此每行都以真实数据包到达客户端），并由真正的抽签截止。它运行在本工具伪造的
 * 谋杀对局之上——后者被全黑的开局界面盖住，保持原样；这里没有 Wathe 的开局尝试，因此由 {@link #tick} 每刻代行被按住的尝试所做的
 * 事，计时停在场景设定的位置（选择还剩 13 秒，阅读还剩 7 秒）。</p>
 *
 * <p>一个场景分两步，每一步都在客户端看到上一步之后才由它请求。{@link #stage} 生成替身（带玩家列表条目的 Fabric 假玩家，与旁观者
 * 用例相同）、发牌、打开开局阶段并完成替身的选择。界面打开、客户端按完按键之后是 {@link #act}：由服务端完成的本地玩家选择、
 * 聊天、抽签。随后 {@link #tick} 为场景“封口”：所要求的一切都已发生（回车做出的选择已从客户端到达）之后，把计时拨动一刻。这次
 * 同步排在布置的消息之后。客户端还会单独等待从键盘发出的表情回传。{@link #shown} 是告示板此刻会发给本地
 * 玩家的内容，供客户端与自己的副本比对。</p>
 */
final class SelfSelectSnapshotStage {
    /** Choosing scenes: 13 s of the 20 left. / 选择场景：20 秒中还剩 13 秒。 */
    private static final int CHOOSING_CLOCK = SelfSelectComponent.READ_TICKS + 13 * 20;
    /** Reading scenes: 7 s of the 10 left. / 阅读场景：10 秒中还剩 7 秒。 */
    private static final int READING_CLOCK = 7 * 20;
    /** Draws the offers and the lottery of every scene. / 每个场景抽取可选名单与抽签所用的种子。 */
    private static final long SEED = 20261214L;
    /** How many seeds a scene whose local player must lose the lottery tries. / 要求本地玩家没抽中的场景最多尝试多少个种子。 */
    private static final int SEED_TRIES = 64;

    /**
     * What the board would send the local player at the end of the last server tick, and whether the scene is
     * sealed. / 上一个服务器刻结束时告示板会发给本地玩家的内容，以及场景是否已封口。
     */
    record Shown(String shot, boolean sealed, Phase phase, int ticksLeft, View view) {
    }

    /** The stand-ins in the world now, by name. / 当前在世界中的替身，按名字。 */
    private static final Map<String, ServerPlayerEntity> STAND_INS = new LinkedHashMap<>();
    /** The shot being staged or held, or null. / 正在布置或维持的图片；没有则为 null。 */
    private static @Nullable SelfSelectSnapshotScene.Shot staged;
    private static long seed;
    private static int offered;
    private static boolean acted;
    private static boolean sealed;
    private static volatile @Nullable Shown shown;
    /** Why the end-of-tick step threw, for the client's report. / 刻末步骤抛出异常的原因，供客户端报告。 */
    private static volatile @Nullable String failure;

    private SelfSelectSnapshotStage() {
    }

    static @Nullable Shown shown() {
        return shown;
    }

    /** The failure of the end-of-tick step, once. / 刻末步骤的失败原因，只返回一次。 */
    static @Nullable String takeFailure() {
        String taken = failure;
        if (taken != null) {
            failure = null;
        }
        return taken;
    }

    /**
     * Start of every shot: drops the opening of the shot before (the board closes on the client, which takes its
     * screen down) and takes its stand-ins out. / 每张图片开始时：丢弃上一张图片的开局阶段（客户端的告示板关闭，界面随之
     * 撤下），并撤出其替身。
     */
    static void clear(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        staged = null;
        shown = null;
        acted = false;
        sealed = false;
        SelfSelectSnapshotAccess.close(server);
        if (!STAND_INS.isEmpty()) {
            for (ServerPlayerEntity entity : STAND_INS.values()) {
                if (!entity.isRemoved()) {
                    entity.getServerWorld().removePlayer(entity, Entity.RemovalReason.DISCARDED);
                }
            }
            server.getPlayerManager().sendToAll(new PlayerRemoveS2CPacket(
                    STAND_INS.values().stream().map(Entity::getUuid).toList()));
            STAND_INS.clear();
        }
    }

    /**
     * The first step of a shot: the table, the opening and the stand-ins' picks. Fails the scene with its reason when
     * the opening does not seat the local player as the scene says. Returns a line for the log.
     * 一张图片的第一步：牌桌、开局阶段与替身的选择。开局阶段没有按场景所说安排本地玩家时，带着原因判该场景失败。返回一行日志。
     */
    static String stage(ServerPlayerEntity player, SelfSelectSnapshotScene.Shot shot) {
        SelfSelectSnapshotScene scene = shot.scene();
        ServerWorld world = player.getServerWorld();
        MinecraftServer server = world.getServer();
        Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
        dealt.put(player, scene.dealt());
        for (SelfSelectSnapshotScene.Other other : scene.others()) {
            dealt.put(spawn(world, other.name(), STAND_INS.size()), other.dealt().get());
        }
        GameWorldComponent.KEY.get(world).sync();
        for (Identifier trait : scene.traits()) {
            if (TraitRegistry.get(trait) == null) {
                throw new IllegalStateException(scene.fileName() + ": no trait " + trait);
            }
        }
        Map<UUID, List<Identifier>> traits = Map.of(player.getUuid(), scene.traits());
        Set<UUID> locked = scene.locked() ? Set.of(player.getUuid()) : Set.of();
        seed = scene.loses() ? losingSeed(world, player, scene, dealt, traits, locked) : SEED;

        SelfSelectSnapshotAccess.open(world, dealt, traits, locked, seed);
        SelfSelectSnapshotAccess.setClock(server, CHOOSING_CLOCK + 1);
        for (SelfSelectSnapshotScene.Other other : scene.others()) {
            if (other.pick() >= 0 && !SelfSelectSnapshotAccess.pick(STAND_INS.get(other.name()), other.pick())) {
                throw new IllegalStateException(scene.fileName() + ": the opening refused " + other.name()
                        + "'s pick of option " + other.pick());
            }
        }
        View view = SelfSelectFlowAccess.shown(server, player);
        if (view.seat() != scene.seat() || view.picks() != scene.picks()) {
            throw new IllegalStateException(scene.fileName() + ": the local player sits as " + view.seat()
                    + (view.picks() ? " and picks" : " and does not pick") + ": " + view);
        }
        if (!scene.picks() && (!scene.dealt().identifier().equals(view.role()) || !view.traits().equals(scene.traits()))) {
            throw new IllegalStateException(scene.fileName() + ": the local player does not read the dealt role and "
                    + "the planned traits: " + view);
        }
        if (scene.dealt() == Noellesroles.UNDERCOVER && view.killerOptions().isEmpty()) {
            throw new IllegalStateException(scene.fileName() + ": the Undercover is shown no killer offer: " + view);
        }
        offered = view.options().size();
        staged = shot;
        acted = false;
        sealed = false;
        return "scene '" + shot.fileName() + "' staged with seed " + seed + ": " + view.seat()
                + (view.picks() ? ", offered " + view.options() : ", reads " + view.role() + " " + view.traits())
                + (view.mates().isEmpty() ? "" : ", faction " + view.mates().stream()
                        .map(SelfSelectSnapshotStage::label).toList())
                + (view.killerOptions().isEmpty() ? "" : ", killers' offer " + view.killerOptions())
                + "; killers " + SelfSelectSnapshotAccess.offered(server, Seat.KILLER)
                + ", witches " + SelfSelectSnapshotAccess.offered(server, Seat.WITCH)
                + ", jiahao " + SelfSelectSnapshotAccess.offered(server, Seat.JIAHAO);
    }

    private static String label(Mate mate) {
        return mate.numbered() ? "#" + mate.number() : mate.name();
    }

    /**
     * The first seed from {@link #SEED} on with which the local player does not get the role they pick, tried on
     * openings that are never opened. / 自 {@link #SEED} 起第一个让本地玩家拿不到所选身份的种子，在从不打开的开局阶段上试出。
     */
    private static long losingSeed(ServerWorld world, ServerPlayerEntity player, SelfSelectSnapshotScene scene,
            Map<ServerPlayerEntity, Role> dealt, Map<UUID, List<Identifier>> traits, Set<UUID> locked) {
        Map<UUID, Integer> picks = new LinkedHashMap<>();
        // The index does not depend on the size of the offer for a pick the server makes. / 由服务端完成的选择，其下标与名单长度无关。
        picks.put(player.getUuid(), scene.pickIndex(Integer.MAX_VALUE));
        for (SelfSelectSnapshotScene.Other other : scene.others()) {
            if (other.pick() >= 0) {
                picks.put(STAND_INS.get(other.name()).getUuid(), other.pick());
            }
        }
        for (long candidate = SEED; candidate < SEED + SEED_TRIES; candidate++) {
            if (!SelfSelectSnapshotAccess.wouldWin(world, dealt, traits, locked, candidate, picks, player.getUuid())) {
                return candidate;
            }
        }
        throw new IllegalStateException(scene.fileName() + ": the local player wins the lottery with every seed from "
                + SEED + " to " + (SEED + SEED_TRIES - 1));
    }

    /**
     * The second step of a shot, once the client has the open screen: the local player's pick when the server makes
     * it, the chat, the lottery. Returns a line for the log.
     * 一张图片的第二步，在客户端已打开界面之后：由服务端完成的本地玩家选择、聊天、抽签。返回一行日志。
     */
    static String act(ServerPlayerEntity player, SelfSelectSnapshotScene.Shot shot) {
        if (staged != shot) {
            throw new IllegalStateException("'" + shot.fileName() + "' is not the staged scene");
        }
        SelfSelectSnapshotScene scene = shot.scene();
        ServerWorld world = player.getServerWorld();
        MinecraftServer server = world.getServer();
        List<Identifier> options = SelfSelectFlowAccess.shown(server, player).options();
        int pick = scene.pickIndex(options.size());
        if (scene.pick() == SelfSelectSnapshotScene.Pick.SERVER && !SelfSelectSnapshotAccess.pick(player, pick)) {
            throw new IllegalStateException(scene.fileName() + ": the opening refused the local player's pick of "
                    + "option " + pick + " of " + options);
        }
        for (SelfSelectSnapshotScene.Line line : scene.chat()) {
            ServerPlayerEntity sender = line.speaker() == null ? player : STAND_INS.get(line.speaker());
            switch (line) {
                case SelfSelectSnapshotScene.Words words -> SelfSelectSnapshotAccess.say(sender, words.text());
                case SelfSelectSnapshotScene.Signal signal -> SelfSelectSnapshotAccess.emote(sender, signal.packet());
            }
        }
        String result = "";
        if (scene.draws()) {
            SelfSelectSnapshotAccess.draw(world, seed, READING_CLOCK + 1);
            View view = SelfSelectFlowAccess.shown(server, player);
            // The result needs the old offer and choice too. A picker who skipped the pick neither won nor lost.
            // 显示抽签结果还要用原来的可选名单与选择。能选而没选的人既非抽中也非落选。
            if (view.role() == null || view.choice() != pick || !view.options().equals(options)) {
                throw new IllegalStateException(scene.fileName() + ": expected a role and the original pick " + pick
                        + " of " + options + " after the draw, got " + view);
            }
            Identifier picked = pick < 0 ? null : options.get(pick);
            if (picked != null && scene.loses() == view.role().equals(picked)) {
                throw new IllegalStateException(scene.fileName() + ": the lottery gave " + view.role() + " for the pick "
                        + picked + ", and the scene wants the local player to " + (scene.loses() ? "lose" : "win"));
            }
            boolean promoted = scene.seat() == Seat.WITCH
                    && !SparkDlcRoles.grandWitch().identifier().equals(view.role());
            if (promoted != SparkDlcRoles.bewitched().identifier().equals(view.startsAs())) {
                throw new IllegalStateException(scene.fileName() + ": starts as " + view.startsAs() + " with the role "
                        + view.role());
            }
            result = ": picked " + picked + ", drawn " + view.role()
                    + (view.startsAs() == null ? "" : ", starts as " + view.startsAs()) + ", traits " + view.traits()
                    + (view.mates().isEmpty() ? "" : ", faction " + view.mates().stream()
                            .map(mate -> label(mate) + "=" + mate.role()).toList());
        }
        acted = true;
        return "scene '" + shot.fileName() + "' acted" + result;
    }

    /**
     * End of every server tick: keeps the staged opening alive and its picks flowing, seals the scene when its steps
     * are done, and notes what the board would send the local player. A failure here ends the scene's staging and is
     * reported by the client.
     * 每个服务器刻结束时：维持已布置的开局阶段并让其选择照常发出，在场景各步骤完成时封口，并记下告示板会发给本地玩家的内容。
     * 这里的失败会终止场景的布置，并由客户端报告。
     */
    static void tick(MinecraftServer server) {
        SelfSelectSnapshotScene.Shot shot = staged;
        if (shot == null || server.getPlayerManager().getPlayerList().isEmpty()) {
            return;
        }
        try {
            ServerPlayerEntity player = server.getPlayerManager().getPlayerList().get(0);
            SelfSelectSnapshotAccess.hold(server);
            SelfSelectComponent board = SelfSelectComponent.KEY.get(server.getScoreboard());
            if (acted && !sealed) {
                int pick = shot.scene().pickIndex(offered);
                // A pick by Enter is on its way from the client; one the lottery closed is in the result.
                // 回车做出的选择正在从客户端赶来；已被抽签截止的选择体现在结果里。
                if (shot.scene().draws() || pick < 0
                        || SelfSelectSnapshotAccess.pickOf(server, player.getUuid()) == pick) {
                    SelfSelectSnapshotAccess.setClock(server, board.ticksLeft() - 1);
                    sealed = true;
                }
            }
            shown = new Shown(shot.fileName(), sealed, board.phase(), board.ticksLeft(),
                    SelfSelectFlowAccess.shown(server, player));
        } catch (RuntimeException exception) {
            staged = null;
            failure = "the self-select stage failed during '" + shot.fileName() + "': " + exception;
        }
    }

    /**
     * One stand-in into the world: tab entry, game mode, a role of the fake round, entity. It stands behind the
     * camera; nothing of the world is in the pictures anyway.
     * 一名替身进入世界：列表条目、游戏模式、伪造对局中的身份、实体。它站在镜头后方；反正图片里看不到世界中的任何东西。
     */
    private static ServerPlayerEntity spawn(ServerWorld world, String name, int index) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-hud-snapshot:self-select:" + name)
                .getBytes(StandardCharsets.UTF_8));
        StandIn entity = new StandIn(world, new GameProfile(uuid, name));
        BlockPos stage = HudSnapshotRound.STAGE;
        entity.refreshPositionAndAngles(stage.getX() - 2.0 + index % 6, stage.getY(), stage.getZ() + 3.5 + index / 6,
                180.0f, 0.0f);
        world.getServer().getPlayerManager().sendToAll(PlayerListS2CPacket.entryFromPlayer(List.of(entity)));
        entity.changeGameMode(GameMode.ADVENTURE);
        GameWorldComponent.KEY.get(world).addRole(entity, WatheRoles.CIVILIAN);
        if (!world.spawnEntity(entity)) {
            throw new IllegalStateException("the world refused stand-in " + name);
        }
        STAND_INS.put(name, entity);
        return entity;
    }

    /** Fabric's fake player; only its constructor is protected. / Fabric 的假玩家；只是其构造器为 protected。 */
    private static final class StandIn extends FakePlayer {
        StandIn(ServerWorld world, GameProfile profile) {
            super(world, profile);
        }
    }
}
