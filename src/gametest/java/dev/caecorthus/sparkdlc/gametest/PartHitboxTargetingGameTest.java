package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPartHit;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * With health mode on a player is hit through its body-part boxes, not its vanilla box (owner 2026-12-03): vanilla's
 * entity ray picks ({@code ProjectileUtil.raycast}, the crosshair; {@code ProjectileUtil.getEntityCollision}, Wathe's
 * gun and knife picks and vanilla projectiles), the lag-compensated hitscan volumes and the {@link PlayerHitVolumes}
 * queries all find an arm that sticks out of the vanilla box and a sleeping body lying far outside its 0.2-block box,
 * and none of them finds the empty space inside the vanilla box in front of the chest. With health mode off every one
 * answers as the vanilla box did. The victim faces +Z, so its left arm is on +X (Minecraft's yaw convention), and a
 * mock player has no pose history, so its current pose is the one tested.
 * 健康模式开启时，玩家按其身体部位箱体、而非原版碰撞箱被命中（所有者 2026-12-03）：原版的实体射线选取
 * （{@code ProjectileUtil.raycast} 即准星；{@code ProjectileUtil.getEntityCollision} 即 Wathe 的枪与刀选靶及原版投射物）、延迟补偿的
 * 即时射线体积以及 {@link PlayerHitVolumes} 的各项查询，都能找到伸出原版碰撞箱的手臂与躺在其 0.2 格碰撞箱之外很远处的睡觉身体，
 * 且都找不到原版碰撞箱内胸前的空当。健康模式关闭时，每一项都与原版碰撞箱的回答一致。受害者面朝 +Z，因此其左臂在 +X 一侧
 * （Minecraft 的偏航角约定）；模拟玩家没有姿态历史，因此测试的是其当前姿态。
 */
public final class PartHitboxTargetingGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    private static final double EPS = 1.0e-6;
    /** Arm height of a standing body: between the hand (12 px) and the shoulder (24 px). / 站立身体的手臂高度。 */
    private static final double ARM_HEIGHT = 18 * PX;
    /** Inside the left arm (4..8 px), outside the 0.3 half-width of the vanilla box. / 左臂内、原版碰撞箱半宽 0.3 之外。 */
    private static final double ARM_SIDE = 0.4;
    /** In front of the chest (2 px deep), still inside the vanilla box. / 胸前（深 2 像素）之外，仍在原版碰撞箱内。 */
    private static final double CHEST_GAP = 0.25;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theArmOutsideTheVanillaBoxIsHitOnlyInHealthMode(TestContext context) {
        Scene scene = new Scene(context, "arm");
        try {
            Vec3d feet = scene.victim.getPos();
            // Along -Z through the left arm. / 沿 -Z 穿过左臂。
            Vec3d start = feet.add(ARM_SIDE, ARM_HEIGHT, 3.0);
            Vec3d end = feet.add(ARM_SIDE, ARM_HEIGHT, -3.0);

            scene.healthMode(true);
            EntityHitResult crosshair = scene.crosshair(start, end);
            check(crosshair != null && crosshair.getEntity() == scene.victim,
                    "health mode: the crosshair does not find the arm: " + crosshair);
            checkNear(crosshair.getPos().z, feet.z + 2 * PX, "health mode: the crosshair enters the arm's front face");
            checkNear(crosshair.getPos().x, feet.x + ARM_SIDE, "health mode: the crosshair entry stays on the ray");
            check(scene.collision(start, end, 0.0F) == scene.victim, "health mode: a gun pick misses the arm");
            check(scene.collision(start, end, 0.3F) == scene.victim, "health mode: a projectile misses the arm");
            BodyPartHit part = BodyHitboxes.resolve(null, scene.victim, start, end);
            check(part.part() == BodyPart.LEFT_ARM && part.direct(), "the ray is not on the left arm: " + part);
            Vec3d inArm = feet.add(ARM_SIDE, ARM_HEIGHT, 0.0);
            check(PlayerHitVolumes.contains(scene.victim, inArm, 0.0), "health mode: the arm is not in the volumes");
            check(inAny(PlayerHitboxHistory.hitVolumes(scene.shooter, scene.victim, 0.0), inArm),
                    "health mode: no lag-compensated volume holds the arm");
            check(inAny(PlayerHitboxHistory.projectileHitVolumes(scene.victim, 0.0), inArm),
                    "health mode: no projectile volume holds the arm");
            check(PlayerHitVolumes.intersects(scene.victim, new Box(inArm, inArm).expand(0.01)),
                    "health mode: a small box at the arm does not touch the player");

            scene.healthMode(false);
            check(scene.crosshair(start, end) == null, "vanilla: the crosshair found an arm outside the box");
            check(scene.collision(start, end, 0.0F) == null, "vanilla: a gun pick found an arm outside the box");
            check(!PlayerHitVolumes.contains(scene.victim, inArm, 0.0), "vanilla: the arm is in the volume");
            check(!inAny(PlayerHitboxHistory.hitVolumes(scene.shooter, scene.victim, 0.0), inArm),
                    "vanilla: a lag-compensated volume holds the arm");
            check(PlayerHitVolumes.current(scene.victim).equals(List.of(scene.victim.getBoundingBox())),
                    "vanilla: the current volumes are not the vanilla box");
        } finally {
            scene.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theEmptyFrontOfTheVanillaBoxIsHitOnlyWithoutHealthMode(TestContext context) {
        Scene scene = new Scene(context, "gap");
        try {
            Vec3d feet = scene.victim.getPos();
            // Along -X in front of the chest and arms. / 沿 -X 掠过胸前与双臂之前。
            Vec3d start = feet.add(3.0, ARM_HEIGHT, CHEST_GAP);
            Vec3d end = feet.add(-3.0, ARM_HEIGHT, CHEST_GAP);
            Vec3d inGap = feet.add(0.0, ARM_HEIGHT, CHEST_GAP);

            scene.healthMode(true);
            check(scene.crosshair(start, end) == null, "health mode: the crosshair found the empty front");
            check(scene.collision(start, end, 0.0F) == null, "health mode: a gun pick found the empty front");
            check(!PlayerHitVolumes.contains(scene.victim, inGap, 0.0), "health mode: the empty front is in the body");
            check(!inAny(PlayerHitboxHistory.hitVolumes(scene.shooter, scene.victim, 0.0), inGap),
                    "health mode: a lag-compensated volume holds the empty front");
            // A projectile's 0.3 margin reaches the chest from 0.25 out. / 投射物 0.3 的余量可从 0.25 外够到胸部。
            check(scene.collision(start, end, 0.3F) == scene.victim, "health mode: the margin of a projectile is lost");

            scene.healthMode(false);
            EntityHitResult crosshair = scene.crosshair(start, end);
            check(crosshair != null && crosshair.getEntity() == scene.victim,
                    "vanilla: the crosshair misses the box: " + crosshair);
            checkNear(crosshair.getPos().x, scene.victim.getBoundingBox().maxX, "vanilla: entry on the box face");
            check(scene.collision(start, end, 0.0F) == scene.victim, "vanilla: a gun pick misses the box");
            check(PlayerHitVolumes.contains(scene.victim, inGap, 0.0), "vanilla: the box does not hold the front");
            check(inAny(PlayerHitboxHistory.hitVolumes(scene.shooter, scene.victim, 0.0), inGap),
                    "vanilla: no lag-compensated volume holds the front");
        } finally {
            scene.restore();
        }
        context.complete();
    }

    /**
     * A sleeping body lies along its yaw with the soles about 1.5 blocks behind the position, while vanilla shrinks
     * its box to 0.2 at the position: a shot down onto the legs hits only in health mode, and the envelope reaches it.
     * 睡觉的身体沿其偏航角躺下，脚底约在位置后方 1.5 格处，而原版把其碰撞箱缩为位置处的 0.2 格：向下打在腿上的射击只有在健康
     * 模式下才命中，包络也能够到那里。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSleepingBodyIsHitWhereItLies(TestContext context) {
        Scene scene = new Scene(context, "sleeper");
        try {
            scene.victim.setPose(EntityPose.SLEEPING);
            check(scene.victim.getBoundingBox().getLengthX() < 0.3, "vanilla did not shrink the sleeping box: "
                    + scene.victim.getBoundingBox());
            Vec3d feet = scene.victim.getPos();
            Vec3d start = feet.add(0.05, 2.0, -1.2);
            Vec3d end = feet.add(0.05, -1.0, -1.2);

            scene.healthMode(true);
            EntityHitResult crosshair = scene.crosshair(start, end);
            check(crosshair != null && crosshair.getEntity() == scene.victim,
                    "health mode: the crosshair misses the sleeping legs: " + crosshair);
            check(scene.collision(start, end, 0.0F) == scene.victim, "health mode: a knife pick misses the legs");
            BodyPartHit part = BodyHitboxes.resolve(null, scene.victim, start, end);
            check((part.part() == BodyPart.LEFT_LEG || part.part() == BodyPart.RIGHT_LEG) && part.direct(),
                    "the shot down at the shins is not on a leg: " + part);
            check(PlayerHitVolumes.envelope(scene.victim).contains(feet.add(0.05, 0.0, -1.2)),
                    "health mode: the envelope does not reach the legs");

            scene.healthMode(false);
            check(scene.crosshair(start, end) == null, "vanilla: the crosshair found legs outside the 0.2 box");
            check(scene.collision(start, end, 0.0F) == null, "vanilla: a pick found legs outside the 0.2 box");
        } finally {
            scene.victim.setPose(EntityPose.STANDING);
            scene.restore();
        }
        context.complete();
    }

    private static boolean inAny(List<Box> volumes, Vec3d point) {
        for (Box volume : volumes) {
            if (volume.contains(point)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A shooter aloft and a victim standing at (1, 2, 1) facing +Z, both real server players in the world; the
     * health-mode switch is put back by {@link #restore}.
     * 空中的射手与站在 (1, 2, 1)、面朝 +Z 的受害者，两者都是世界中的真实服务端玩家；健康模式开关由 {@link #restore} 恢复。
     */
    private static final class Scene {
        final ServerWorld world;
        final ServerPlayerEntity shooter;
        final ServerPlayerEntity victim;
        private final HealthModeComponent mode;
        private final boolean modeBefore;

        Scene(TestContext context, String name) {
            world = context.getWorld();
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            shooter = newPlayer(context, name + "_shooter");
            shooter.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 6, 4))));
            victim = newPlayer(context, name + "_victim");
            victim.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1))));
            victim.setYaw(0.0F);
            victim.setHeadYaw(0.0F);
            victim.bodyYaw = 0.0F;
            victim.setPitch(0.0F);
            check(world.spawnEntity(shooter) && world.spawnEntity(victim), "the players are in the world");
        }

        void healthMode(boolean on) {
            mode.setEnabled(on);
            check(PlayerHitVolumes.usesBodyParts(world) == on, "the switch does not answer " + on);
        }

        /** Vanilla's crosshair pick along the ray, as {@code GameRenderer} asks it. / 沿射线的原版准星选取。 */
        @Nullable EntityHitResult crosshair(Vec3d start, Vec3d end) {
            Box search = new Box(start, end).expand(1.0);
            return ProjectileUtil.raycast(shooter, start, end, search, onlyVictim(), start.squaredDistanceTo(end));
        }

        /** Vanilla's entity collision along the ray with {@code margin}. / 沿射线、余量为 {@code margin} 的原版实体碰撞。 */
        @Nullable Entity collision(Vec3d start, Vec3d end, float margin) {
            Box search = new Box(start, end).expand(1.0);
            EntityHitResult hit = ProjectileUtil.getEntityCollision(world, shooter, start, end, search, onlyVictim(),
                    margin);
            return hit == null ? null : hit.getEntity();
        }

        private Predicate<Entity> onlyVictim() {
            return entity -> entity == victim;
        }

        void restore() {
            mode.setEnabled(modeBefore);
            for (ServerPlayerEntity player : List.of(shooter, victim)) {
                if (!player.isRemoved()) {
                    player.remove(Entity.RemovalReason.DISCARDED);
                }
            }
        }
    }

    /** See {@code ProjectileBodyHitGameTest#newPlayer}. / 见 {@code ProjectileBodyHitGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-part-hitbox-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void checkNear(double actual, double expected, String what) {
        check(Math.abs(actual - expected) < EPS, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
