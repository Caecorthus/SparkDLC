package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import dev.caecorthus.sparkdlc.item.noose.NooseRules;
import dev.caecorthus.sparkdlc.item.noose.NooseSnapshotAccess;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.record.GameRecordManager;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.BlockPos;

/**
 * Server half of the noose scenes ({@link NooseSnapshotScene}): a little room on the HUD harness's stage, nooses
 * spawned the way {@code NoosePlacement} does (the local player as placer, the current Wathe match id), a hanged
 * victim, and the clocks held still. Every method runs on the server thread.
 *
 * <p>What would undo a scene, and how it is kept from doing so: the noose's self-check wants a running round, the
 * match it was placed in and a placer who is online, playing and alive (the round is the harness's fake one, a Wathe
 * match record is opened in {@link #begin}, and the placer is always the local player). An idle noose would catch
 * anyone but its placer who walks under it (the stand-in exists only while hanged). The strangle clock would advance
 * every tick and kill at {@link NooseRules#STRANGLE_TICKS}, and the rescue clock would run out or time out without
 * presses: {@link #pin} writes both back at the end of every server tick, alternating between two neighbouring
 * values so that each sync is a change and the client takes it as is instead of predicting the clock onward
 * ({@code NooseClientRules.predictTicks}). The neighbouring values show the same seconds and the same bar, and never
 * hit a head-damage or choke tick.</p>
 *
 * 套绳场景（{@link NooseSnapshotScene}）的服务端部分：在 HUD 工具的台子上搭一个小房间，按 {@code NoosePlacement} 的方式生成套绳
 * （放置者为本地玩家，对局 id 为当前 Wathe 对局），吊起受害者，并让计时保持不动。所有方法都在服务器线程上运行。
 *
 * <p>会破坏场景的因素及其应对：套绳自检要求对局进行中、仍是放置时的对局、放置者在线且参与并存活（对局是本工具伪造的那一局，
 * {@link #begin} 会开启一条 Wathe 对局记录，放置者始终是本地玩家）。空闲套绳会套住从其下方经过的除放置者以外的任何人（替身只在
 * 被吊时存在）。勒杀计时每 tick 前进并在 {@link NooseRules#STRANGLE_TICKS} 致死，解救计时会走完或因无人按压而超时：{@link #pin}
 * 在每个服务器 tick 结束时把两者写回，并在两个相邻值之间交替，使每次同步都是一次变化，客户端便直接采用而不是继续预测
 * （{@code NooseClientRules.predictTicks}）。两个相邻值显示相同的秒数与相同的进度条，也从不落在头部伤害或窒息声的 tick 上。</p>
 */
final class NooseSnapshotStage {
    private static final BlockPos STAGE = HudSnapshotRound.STAGE;
    /** The ceiling block of the noose three blocks ahead. / 前方三格处套绳所挂的天花板方块。 */
    static final BlockPos FRONT_KNOT = STAGE.add(0, 3, -3);
    /** The ceiling block right above the local player. / 本地玩家正上方的天花板方块。 */
    static final BlockPos OVERHEAD_KNOT = STAGE.add(0, 3, 0);
    /** A block behind the wall (z -4), for the instinct scene. / 墙（z -4）后的方块，用于本能场景。 */
    static final BlockPos HIDDEN_KNOT = STAGE.add(2, 3, -6);
    private static final String STAND_IN_NAME = "NooseVictim";
    /**
     * One identity for every stand-in, so every picture shows the same default skin (chosen by the UUID's hash).
     * 所有替身共用一个身份，因此每张图片显示相同的默认皮肤（由 UUID 的哈希决定）。
     */
    private static final UUID STAND_IN_UUID = UUID.nameUUIDFromBytes(
            "sparkdlc hud snapshot noose stand-in".getBytes(StandardCharsets.UTF_8));
    private static final Block[] BAND = {
            Blocks.RED_WOOL, Blocks.ORANGE_WOOL, Blocks.YELLOW_WOOL, Blocks.LIME_WOOL, Blocks.GREEN_WOOL,
            Blocks.CYAN_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.BLUE_WOOL, Blocks.PURPLE_WOOL, Blocks.MAGENTA_WOOL,
            Blocks.PINK_WOOL};

    private static NooseSnapshotStandIn standIn;
    /** The noose whose clocks {@link #pin} holds, or null. / {@link #pin} 维持其计时的套绳；没有则为 null。 */
    private static NooseEntity held;
    private static int heldHangTicks;
    private static ServerPlayerEntity heldRescuer;
    private static int heldRescueTicks;
    private static volatile String trouble;

    private NooseSnapshotStage() {
    }

    /** Why the staged scene fell apart on the server, or null. / 已布置的场景在服务端被破坏的原因；没有则为 null。 */
    static String trouble() {
        return trouble;
    }

    /**
     * Once per run, after {@code HudSnapshotRound.buildStage}: a stone floor, a three-block-wide stone ceiling three
     * blocks above it reaching from the wall to over the player, a lone ceiling block behind the wall, and a band of
     * coloured wool across the wall at eye height (something for the strangle view to grey out).
     * 每次运行一次，在 {@code HudSnapshotRound.buildStage} 之后：石质地板，其上方三格处从墙边一直延伸到玩家头顶、三格宽的石质天花板，
     * 墙后一块单独的天花板方块，以及横贯墙面、与眼睛同高的一条彩色羊毛带（供勒杀画面去色）。
     */
    static void build(ServerWorld world) {
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                world.setBlockState(STAGE.add(dx, -1, dz), Blocks.STONE.getDefaultState());
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -3; dz <= 0; dz++) {
                world.setBlockState(STAGE.add(dx, 3, dz), Blocks.STONE.getDefaultState());
            }
        }
        world.setBlockState(HIDDEN_KNOT, Blocks.STONE.getDefaultState());
        for (int dx = -5; dx <= 5; dx++) {
            Block wool = BAND[dx + 5];
            world.setBlockState(STAGE.add(dx, 0, -4), wool.getDefaultState());
            world.setBlockState(STAGE.add(dx, 1, -4), wool.getDefaultState());
        }
    }

    /** Once per run, after the round is faked: a Wathe match record, for the nooses' match id. / 每次运行一次：开启 Wathe 对局记录。 */
    static void begin(ServerPlayerEntity local) {
        ServerWorld world = local.getServerWorld();
        GameRecordManager.startMatch(world, GameWorldComponent.KEY.get(world));
    }

    /**
     * Puts the server into a scene, right after {@code HudSnapshotRound.apply} gave the local player the scene's role:
     * clears the scene before, puts the local player back on the stage facing north, then builds this one.
     * 把服务端置入一个场景，紧接在 {@code HudSnapshotRound.apply} 给本地玩家设好场景身份之后：清除上一个场景，把本地玩家放回台子并朝北，
     * 再布置本场景。
     */
    static void stage(ServerPlayerEntity local, NooseSnapshotScene scene) {
        ServerWorld world = local.getServerWorld();
        clear(world, local);
        local.teleport(world, STAGE.getX() + 0.5, STAGE.getY(), STAGE.getZ() + 0.5, NooseSnapshotScene.CAMERA_YAW,
                scene.pitch());
        switch (scene.layout()) {
            case IDLE -> spawnNoose(world, FRONT_KNOT, local);
            case INSTINCT -> {
                spawnNoose(world, FRONT_KNOT, local);
                spawnNoose(world, HIDDEN_KNOT, local);
            }
            case HANGED_OTHER, RESCUER -> {
                NooseEntity noose = spawnNoose(world, FRONT_KNOT, local);
                ServerPlayerEntity victim = spawnStandIn(local, FRONT_KNOT, scene.standInYaw());
                hang(noose, victim, scene);
                if (scene.rescueTicks() >= 0) {
                    heldRescuer = local;
                    heldRescueTicks = scene.rescueTicks();
                }
            }
            case VICTIM -> hang(spawnNoose(world, OVERHEAD_KNOT, local), local, scene);
        }
        pin(world.getServer());
    }

    /**
     * End of every server tick: the held noose's clocks back to the scene's values (alternating, see the class
     * comment), and the rescue kept pressed.
     * 每个服务器 tick 结束时：把维持中套绳的计时写回场景的数值（交替，见类注释），并让解救保持按压。
     */
    static void pin(MinecraftServer server) {
        NooseEntity noose = held;
        if (noose == null) {
            return;
        }
        if (noose.isRemoved() || !noose.isOccupied()) {
            trouble = "the held noose was " + (noose.isRemoved() ? "removed" : "emptied") + " on the server";
            held = null;
            return;
        }
        int parity = server.getTicks() & 1;
        NooseSnapshotAccess.setHangTicks(noose, heldHangTicks + parity);
        if (heldRescuer != null) {
            NooseSnapshotAccess.setRescue(noose, heldRescuer.getId(), heldRescueTicks + parity,
                    noose.getWorld().getTime());
        }
    }

    private static void hang(NooseEntity noose, ServerPlayerEntity victim, NooseSnapshotScene scene) {
        if (!NooseSnapshotAccess.hang(noose, victim)) {
            throw new IllegalStateException(victim.getName().getString() + " could not ride the noose");
        }
        held = noose;
        heldHangTicks = scene.hangTicks();
    }

    /** As {@code NoosePlacement.place} does: under the block's DOWN face, placer and match id. / 与放置逻辑相同。 */
    private static NooseEntity spawnNoose(ServerWorld world, BlockPos knot, ServerPlayerEntity placer) {
        NooseEntity noose = SparkDlcEntities.noose().create(world);
        if (noose == null) {
            throw new IllegalStateException("the noose entity type created nothing");
        }
        noose.refreshPositionAndAngles(knot.getX() + 0.5, NooseRules.entityY(knot.getY()), knot.getZ() + 0.5, 0.0F,
                0.0F);
        noose.setOwner(placer.getUuid(), SeekerTargeting.currentMatchId(world));
        if (noose.matchId() == null) {
            throw new IllegalStateException("no Wathe match is open, the noose would discard itself");
        }
        if (!world.spawnEntity(noose)) {
            throw new IllegalStateException("the world refused the noose at " + knot);
        }
        return noose;
    }

    /**
     * A civilian stand-in on the floor under {@code knot}, facing {@code yaw}. The client is told of the player
     * before the entity is tracked (an unlisted player is never spawned on a client), and it spawns there fresh, so
     * its body is drawn turned the way its head is.
     * 在 {@code knot} 下方地板上、朝向 {@code yaw} 的平民替身。实体被追踪之前先把该玩家告知客户端（不在玩家列表中的玩家永远不会在
     * 客户端生成），且它是在该处新生成的，因此身体与头部朝向一致。
     */
    private static ServerPlayerEntity spawnStandIn(ServerPlayerEntity local, BlockPos knot, float yaw) {
        ServerWorld world = local.getServerWorld();
        NooseSnapshotStandIn player = new NooseSnapshotStandIn(world, new GameProfile(STAND_IN_UUID, STAND_IN_NAME));
        player.refreshPositionAndAngles(knot.getX() + 0.5, STAGE.getY(), knot.getZ() + 0.5, yaw, 0.0F);
        player.setHeadYaw(yaw);
        player.setBodyYaw(yaw);
        local.networkHandler.sendPacket(new PlayerListS2CPacket(
                EnumSet.of(PlayerListS2CPacket.Action.ADD_PLAYER, PlayerListS2CPacket.Action.UPDATE_GAME_MODE),
                List.of(player)));
        world.onPlayerConnected(player);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        game.addRole(player, WatheRoles.CIVILIAN);
        game.sync();
        standIn = player;
        return player;
    }

    /** Every noose goes (letting its victim down), the stand-in leaves. / 移除所有套绳（放下其受害者），替身离开。 */
    private static void clear(ServerWorld world, ServerPlayerEntity local) {
        held = null;
        heldRescuer = null;
        trouble = null;
        for (NooseEntity noose : world.getEntitiesByType(TypeFilter.instanceOf(NooseEntity.class), Entity::isAlive)) {
            noose.discard();
        }
        if (standIn != null) {
            GameWorldComponent.KEY.get(world).getRoles().remove(standIn.getUuid());
            world.removePlayer(standIn, Entity.RemovalReason.DISCARDED);
            local.networkHandler.sendPacket(new PlayerRemoveS2CPacket(List.of(standIn.getUuid())));
            standIn = null;
        }
    }
}
