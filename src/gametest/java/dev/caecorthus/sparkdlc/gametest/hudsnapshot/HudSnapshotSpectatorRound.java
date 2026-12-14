package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.ward.Wards;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

/**
 * Server half of a spectator case ({@link HudSnapshotSpectators}): spawns the stand-in passengers, kills the local
 * player into a spectator, and takes everything away again before the next case. Every method runs on the server
 * thread.
 *
 * <p>A stand-in is added the way a joining player reaches the others: its tab-list entry first (a client spawns a player
 * entity only for a UUID it has an entry for), then the entity, which the entity tracker sends to every player in range.
 * It is a Fabric {@code FakePlayer}: it never ticks and swallows the packets sent to it, and it is never in the player
 * manager, so the per-player server ticks of the body conditions (bleeding damage, pain, tremor), which walk the player
 * manager's list, pass it by and its state stays as staged. Its Wathe role (a civilian) makes it playing and alive on
 * both sides; it is invulnerable.</p>
 *
 * <p>Timing, by end-of-tick steps of {@link #tick} after {@link #prepare}: step 1 spawns the {@code BEFORE_DEATH} and
 * {@code DAMAGED_AFTER_DEATH} stand-ins (the round is on by then even for the first case, which {@code begin} switches on
 * after the case), the first ones with their state; step 2 kills the local player as Wathe's {@code killPlayer} does
 * (spectator mode, marked dead) and moves it to its viewpoint; step 2 runs after {@code BodyHealthSpectators}' own
 * end-of-tick step of the same tick (registered earlier, by the mod), so that step sees the new spectator only on the
 * next tick and sends the catch-up then; step {@link #LATE_STEP} writes the {@code DAMAGED_AFTER_DEATH} states, spawns
 * the {@code AFTER_DEATH} stand-ins and, for {@code EYES}, attaches the spectator's camera.</p>
 *
 * 旁观者用例（{@link HudSnapshotSpectators}）的服务端部分：生成替身乘客、让本地玩家死亡成为旁观者，并在下一个用例之前把一切撤掉。
 * 所有方法都在服务器线程上运行。
 *
 * <p>替身的加入方式与加入的玩家到达其他人那里的方式相同：先是玩家列表条目（客户端只为有条目的 UUID 生成玩家实体），然后是实体，
 * 由实体追踪器发给范围内的每名玩家。它是 Fabric {@code FakePlayer}：从不 tick，吞掉发给它的数据包，且从不在玩家管理器中，因此遍历
 * 玩家管理器列表的伤病状态逐玩家服务端 tick（出血伤害、疼痛、战栗）会跳过它，其状态保持布置时的样子。它的 Wathe 身份（平民）使其在
 * 两端都是参与且存活；它不会受伤。</p>
 *
 * <p>时序，按 {@link #prepare} 之后 {@link #tick} 的刻末步骤：第 1 步生成 {@code BEFORE_DEATH} 与 {@code DAMAGED_AFTER_DEATH}
 * 替身（此时对局已经开启，即使是第一个用例也是如此，{@code begin} 在用例之后才开启对局），前者带上其状态；第 2 步像 Wathe 的
 * {@code killPlayer} 那样让本地玩家死亡（旁观模式、标记为死亡）并移到其观看位置；第 2 步在同一刻 {@code BodyHealthSpectators} 自己的
 * 刻末步骤（由模组更早注册）之后运行，因此那个步骤要到下一刻才看到新旁观者并在那时补发；第 {@link #LATE_STEP} 步写入
 * {@code DAMAGED_AFTER_DEATH} 的状态、生成 {@code AFTER_DEATH} 替身，并在 {@code EYES} 时附身到目标视角。</p>
 */
final class HudSnapshotSpectatorRound {
    /** Three ticks after the death: the catch-up (one tick after it) is long over. / 死亡后三刻：补发（死亡后一刻）早已结束。 */
    private static final int LATE_STEP = 5;

    /** The stand-ins in the world now, by UUID. / 当前在世界中的替身，按 UUID。 */
    private static final Map<UUID, ServerPlayerEntity> SPAWNED = new LinkedHashMap<>();
    /** The scene being staged or held, or null. / 正在布置或维持的场景；没有则为 null。 */
    private static @Nullable HudSnapshotSpectators scene;
    /** End-of-tick steps taken since {@link #prepare}. / 自 {@link #prepare} 以来已执行的刻末步骤数。 */
    private static int step;
    /** Whether anything of a spectator case is left to take back. / 是否还有旁观者用例的东西需要撤回。 */
    private static boolean staged;
    /** Where {@code HudSnapshotRound.begin} put the player, for the way back. / {@code HudSnapshotRound.begin} 放置玩家的朝向，供返回时使用。 */
    private static float stageYaw, stagePitch;

    private HudSnapshotSpectatorRound() {
    }

    static void rememberStage(float yaw, float pitch) {
        stageYaw = yaw;
        stagePitch = pitch;
    }

    /**
     * Start of every case, before the local player is put into it: takes away whatever a spectator case before left
     * (stand-ins, tab entries, the dead mark, spectator mode, the camera, the viewpoint) and, for a spectator case,
     * schedules its steps. Nothing at all happens for a run of HUD and inventory cases only.
     * 每个用例开始时、在本地玩家被置入之前：撤掉之前的旁观者用例留下的一切（替身、列表条目、死亡标记、旁观模式、镜头、观看位置），
     * 若本用例是旁观者用例则安排其步骤。只有 HUD 与背包用例的运行不会发生任何事。
     */
    static void prepare(ServerPlayerEntity player, HudSnapshotCase snapshotCase) {
        if (staged) {
            removeStandIns(player.getServer());
            player.setCameraEntity(player);
            // Clears the roles, the profiles and the dead mark; HudSnapshotRound.apply gives the role again right after.
            // 清除身份、档案与死亡标记；HudSnapshotRound.apply 紧接着重新赋予身份。
            GameWorldComponent.KEY.get(player.getWorld()).clearRoleMap();
            if (snapshotCase.spectators() == null) {
                player.changeGameMode(GameMode.ADVENTURE);
                player.teleport(player.getServerWorld(), HudSnapshotRound.STAGE.getX() + 0.5,
                        HudSnapshotRound.STAGE.getY(), HudSnapshotRound.STAGE.getZ() + 0.5, stageYaw, stagePitch);
                staged = false;
            }
        }
        scene = snapshotCase.spectators();
        step = 0;
        if (scene != null) {
            staged = true;
        }
    }

    /**
     * End of every server tick ({@code HudSnapshotRound.pin}): the next step of the scene, then what is wrong with it,
     * or null. / 每个服务器 tick 结束时（{@code HudSnapshotRound.pin}）：场景的下一步，然后返回其出错之处；没有则为 null。
     */
    static @Nullable String tick(ServerPlayerEntity player, HudSnapshotCase snapshotCase) {
        HudSnapshotSpectators current = scene;
        if (current == null || snapshotCase.spectators() != current) {
            return null;
        }
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        step++;
        if (step == 1) {
            for (HudSnapshotSpectators.StandIn standIn : current.standIns()) {
                switch (standIn.arrival()) {
                    case BEFORE_DEATH -> spawn(world, current, standIn, true);
                    case DAMAGED_AFTER_DEATH -> spawn(world, current, standIn, false);
                    case AFTER_DEATH -> {
                    }
                }
            }
            game.sync();
        } else if (step == 2) {
            // As GameFunctions.killPlayer does to its victim. / 与 GameFunctions.killPlayer 对受害者所做的一样。
            player.changeGameMode(GameMode.SPECTATOR);
            game.markPlayerDead(player.getUuid());
            game.sync();
            Vec3d viewer = HudSnapshotSpectators.VIEWER;
            player.teleport(world, viewer.x, viewer.y, viewer.z, HudSnapshotSpectators.VIEWER_YAW,
                    HudSnapshotSpectators.VIEWER_PITCH);
        } else if (step == LATE_STEP) {
            for (HudSnapshotSpectators.StandIn standIn : current.standIns()) {
                switch (standIn.arrival()) {
                    case DAMAGED_AFTER_DEATH -> stageState(SPAWNED.get(standIn.uuid()), standIn);
                    case AFTER_DEATH -> spawn(world, current, standIn, true);
                    case BEFORE_DEATH -> {
                    }
                }
            }
            game.sync();
            HudSnapshotSpectators.StandIn target = current.targetStandIn();
            if (current.view() == HudSnapshotSpectators.View.EYES && target != null) {
                player.setCameraEntity(SPAWNED.get(target.uuid()));
            }
        }
        return step < 2 ? null : trouble(player, current, game);
    }

    /**
     * Whether the local player stands, for the client's readiness check, where its spectator case wants it.
     * / 本地玩家是否处于旁观者用例所要求的状态（供客户端就绪检查参考）。
     */
    private static @Nullable String trouble(ServerPlayerEntity player, HudSnapshotSpectators current,
            GameWorldComponent game) {
        List<String> wrong = new ArrayList<>();
        if (!game.isRunning()) {
            wrong.add("status " + game.getGameStatus());
        }
        if (!player.isSpectator() || !game.isPlayerDead(player.getUuid())) {
            wrong.add("the local player is not a dead spectator (game mode " + player.interactionManager.getGameMode()
                    + ", dead " + game.isPlayerDead(player.getUuid()) + ")");
        }
        if (step >= LATE_STEP) {
            for (HudSnapshotSpectators.StandIn standIn : current.standIns()) {
                ServerPlayerEntity spawned = SPAWNED.get(standIn.uuid());
                if (spawned == null || spawned.isRemoved() || !GameFunctions.isPlayerPlayingAndAlive(spawned)
                        || spawned.isSpectator()) {
                    wrong.add(standIn.name() + " is no longer a living passenger");
                }
            }
        }
        return wrong.isEmpty() ? null : "spectator scene: " + String.join("; ", wrong);
    }

    /**
     * One stand-in into the world: tab entry, game mode, role, entity; with {@code withState} its health and
     * conditions are written before the entity is added (so for an {@code AFTER_DEATH} one they first travel with the
     * start of tracking). / 一名替身进入世界：列表条目、游戏模式、身份、实体；{@code withState} 时在加入实体之前写入其血量与伤病
     * （因此对 {@code AFTER_DEATH} 替身而言，它们首先随开始追踪一同送出）。
     */
    private static void spawn(ServerWorld world, HudSnapshotSpectators current, HudSnapshotSpectators.StandIn standIn,
            boolean withState) {
        MinecraftServer server = world.getServer();
        StandInPlayer entity = new StandInPlayer(world, new GameProfile(standIn.uuid(), standIn.name()));
        int index = current.standIns().indexOf(standIn);
        Vec3d at = current.position(index);
        float yaw = current.yaw(index);
        entity.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0.0f);
        entity.setHeadYaw(yaw);
        entity.setBodyYaw(yaw);
        server.getPlayerManager().sendToAll(PlayerListS2CPacket.entryFromPlayer(List.of(entity)));
        entity.changeGameMode(GameMode.ADVENTURE);
        GameWorldComponent.KEY.get(world).addRole(entity, WatheRoles.CIVILIAN);
        if (withState) {
            stageState(entity, standIn);
        }
        if (!world.spawnEntity(entity)) {
            throw new IllegalStateException("the world refused stand-in " + standIn.name());
        }
        SPAWNED.put(standIn.uuid(), entity);
    }

    /** Health and ward, then bleeding and fractures, through the public writers. / 先设血量与灵障、再设出血与骨折，经由公开的写入方法。 */
    private static void stageState(@Nullable ServerPlayerEntity entity, HudSnapshotSpectators.StandIn standIn) {
        if (entity == null) {
            throw new IllegalStateException("stand-in " + standIn.name() + " was never spawned");
        }
        int[] health = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            health[part.ordinal()] = standIn.health(part);
        }
        BodyHealthComponent.KEY.get(entity).restore(health);
        Wards.set(entity, standIn.ward());
        HudSnapshotRound.stageConditions(entity, standIn.name(), standIn.conditions());
    }

    /**
     * Every stand-in out: the entity first (its tracker sends the removal), then the tab entry, as a leaving player
     * goes. / 撤出所有替身：先移除实体（其追踪器发送移除），再移除列表条目，与玩家离开时的顺序相同。
     */
    private static void removeStandIns(MinecraftServer server) {
        if (SPAWNED.isEmpty()) {
            return;
        }
        for (ServerPlayerEntity entity : SPAWNED.values()) {
            if (!entity.isRemoved()) {
                entity.getServerWorld().removePlayer(entity, Entity.RemovalReason.DISCARDED);
            }
        }
        server.getPlayerManager().sendToAll(new PlayerRemoveS2CPacket(List.copyOf(SPAWNED.keySet())));
        SPAWNED.clear();
    }

    /** Fabric's fake player; only its constructor is protected. / Fabric 的假玩家；只是其构造器为 protected。 */
    private static final class StandInPlayer extends FakePlayer {
        StandInPlayer(ServerWorld world, GameProfile profile) {
            super(world, profile);
        }
    }
}
