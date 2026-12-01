package dev.caecorthus.sparkdlc.role.witch.potiongunner.launcher;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetRules;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDamageRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Server-only launcher backblast (owner rule): every shot that actually launched a shell makes one ordinary,
 * non-forced kill attempt on the nearest player in the horizontal lane straight behind the gunner (D-R2: yaw only,
 * from the eye, clipped at the first block or door, line of sight required) — killed, or stopped by a shield. Where
 * the body-health pool covers that player the attempt is a body hit of {@link PotionGunnerRules#BACKBLAST_DAMAGE}
 * on the part the lane strikes, and the kill runs only if the pool is then lethal (a shield takes the whole hit). Any
 * faction is hit, allies included; the gunner never is; Wathe-dead, spectator or creative players, players under
 * the Last Escape trait, and players the affect veto isolates (Wraith/Vendetta) are transparent. The
 * kill runs inside {@code JudgeKillAttribution.runWith} for the gunner, so a Judge sentence covers it. No fallback
 * effects and no +15 reward; the kill bounty follows the normal faction rules. An off-match presentation shot
 * ({@code OffMatchUse}) vents the same flame and sound but touches no player or Seeker device. The geometry lives in
 * {@link PotionBackblastRules}.
 * 仅服务端的炮筒尾焰（所有者规则）：每次真正射出炮弹时，对药炮手正后方水平通道内最近的一名玩家进行一次普通、非强制的
 * 击杀判定（D-R2：只跟随偏航角，从眼部出发，遇到第一个方块或门即截断，需要视线）——直接死亡，或被护盾挡下。部位血量池
 * 覆盖该玩家时，这次判定是对通道击中部位的一次 {@link PotionGunnerRules#BACKBLAST_DAMAGE} 部位受击，只有血量池因此致死
 * 才执行击杀（护盾接下整次受击）。不分阵营，
 * 含队友；永不包括药炮手本人；Wathe 判定死亡、旁观或创造模式的玩家、处于最后逃脱词条的玩家，以及被
 * 影响否决隔离（怨灵/复仇者）的玩家视为透明。击杀在为药炮手执行的 {@code JudgeKillAttribution.runWith}
 * 内进行，因此审判官的判决同样覆盖它。没有后续负面效果，也没有 +15 奖励；击杀赏金按正常阵营规则结算。场外仅表现的射击
 * （{@code OffMatchUse}）喷出同样的火焰与声音，但不触及任何玩家或搜寻者设备。几何判定位于 {@link PotionBackblastRules}。
 */
public final class PotionBackblastService {
    private static final double PARTICLE_STEP = 0.25;

    private PotionBackblastService() {
    }

    /**
     * Call once per launched shell, after the launch succeeded, with the shot's yaw (the pitch never tilts the lane);
     * {@code presentation} marks an off-match shot, which stops after the flame and sound.
     * 每颗成功射出的炮弹调用一次，传入该次发射的偏航角（俯仰角从不使通道倾斜）；{@code presentation} 表示场外射击，
     * 只喷出火焰与声音。
     */
    public static void fire(ServerPlayerEntity gunner, float fireYaw, boolean presentation) {
        ServerWorld world = gunner.getServerWorld();
        Vec3d origin = gunner.getEyePos();
        Vec3d backwards = PotionBackblastRules.backwards(fireYaw);
        double length = PotionBackblastRules.laneLength(blockDistance(world, gunner, origin, backwards));
        present(world, gunner, origin, backwards, length);
        RangedSmokeCarve.tunnel(world, origin, origin.add(backwards.multiply(length)),
                BearRicochetRules.BACKBLAST_TUNNEL_RADIUS); // BEAR: blast lane / 尾焰通道
        if (presentation) {
            return;
        }
        Optional<PotionBackblastRules.Hit<ServerPlayerEntity>> victim =
                PotionBackblastRules.nearestHit(lane(world, gunner, origin, backwards, length));
        // Seeker seam, nearest wins: the victim's distance is measured on its real box (the measure device rays use),
        // and only a breakable device strictly nearer absorbs the backblast and breaks; nobody behind it is hit; a tie
        // goes to the player. / 搜寻者接缝，最近者命中：受害者距离按其真实碰撞箱量取（与设备射线同一量法），只有严格
        // 更近的可破坏设备才会吸收尾焰并被打坏，其后方的人不受影响；距离相同时命中玩家。
        double reach = victim.map(PotionBackblastRules.Hit::distance).orElse(length);
        // Raven Form seam: a crow in the lane, measured by the player rule, takes the backblast when strictly nearer than
        // the victim (a tie goes to the player); the puppet and device steps then compete with the crow's distance.
        // 化鸦接缝：按玩家规则量取的通道内乌鸦严格近于受害者时承受尾焰（距离相同时归玩家）；皮套与设备步骤随后与乌鸦的距离比较。
        PotionBackblastRules.Hit<BlackRavenCrowTargets.Target> crow = BlackRavenCrowHits.backblastLane(gunner, origin,
                backwards, length, reach, SparkDlcDeathReasons.POTION_BACKBLAST);
        if (crow != null) {
            reach = crow.distance();
        }
        // Magician seam: a puppet strictly nearer than the victim and than any device takes the backblast instead.
        // 魔术师接缝：严格近于受害者且近于任何设备的皮套改为承受尾焰。
        if (MagicianPuppetHits.onPotionBackblast(gunner, origin, backwards, length, reach)) {
            return;
        }
        if (SeekerDeviceHits.onPotionBackblast(gunner, origin, backwards, reach)) {
            return;
        }
        if (crow != null) {
            victim = Optional.of(new PotionBackblastRules.Hit<>(BlackRavenCrowTargets.substitute(crow.target()),
                    crow.distance(), true));
        }
        boolean standIn = crow != null;
        Vec3d end = origin.add(backwards.multiply(length));
        victim.ifPresent(hit -> JudgeKillAttribution.runWith(world, gunner.getUuid(),
                () -> strike(world, gunner, hit.target(), origin, end, standIn)));
    }

    /**
     * The backblast's blow on {@code target}, inside the Judge scope the kill always ran in. Where the body-health pool
     * covers a target the lane itself reached, the part its axis {@code origin → end} strikes (the target's current
     * pose, as the lane measures current boxes; a target only the lane's width grazed takes it on the part nearest
     * the axis) takes {@link PotionGunnerRules#BACKBLAST_DAMAGE} through the armour over it, from the gunner's eyes,
     * and the old kill runs only if that leaves the pool lethal. Nothing of the launcher depends on the kill.
     * Elsewhere (health mode off, a target outside the round) and for a Raven Form crow's owner ({@code standIn}) the
     * old kill runs as it always did.
     * 尾焰对 {@code target} 的一击，位于击杀一向所在的法官作用域内。部位血量池覆盖通道本身触及的目标时，通道轴线
     * {@code origin → end} 击中的部位（目标的当前姿态，与通道量取当前碰撞箱一致；只被通道宽度擦到的目标由离轴线最近的部位
     * 承受）经其上护甲承受 {@link PotionGunnerRules#BACKBLAST_DAMAGE}，来源为药炮手的眼睛，只有血量池因此致死才执行原有的击杀。
     * 炮筒的任何东西都不依赖击杀。其余情况（血量模式关闭、目标不在对局中）以及化鸦乌鸦的主人（{@code standIn}）照旧执行原有的
     * 击杀。
     */
    private static void strike(ServerWorld world, ServerPlayerEntity gunner, ServerPlayerEntity target, Vec3d origin,
                               Vec3d end, boolean standIn) {
        Runnable kill = () -> GameFunctions.killPlayer(target, true, gunner, SparkDlcDeathReasons.POTION_BACKBLAST);
        if (standIn || !BodyDamageService.applies(target)) {
            kill.run();
            return;
        }
        BodyDamageService.land(BodyHit
                .of(target, world.getDamageSources().explosion(null, gunner), gunner,
                        SparkDlcDeathReasons.POTION_BACKBLAST)
                .onRay(null, origin, end, PotionGunnerRules.BACKBLAST_DAMAGE)
                .onLanding(() -> world.sendEntityDamage(target, world.getDamageSources().generic()))
                .build(), kill);
    }

    /** Distance to the first COLLIDER block (closed doors included) on the full lane, or -1. / 完整通道上第一个方块的距离，否则 -1。 */
    private static double blockDistance(ServerWorld world, ServerPlayerEntity gunner, Vec3d origin, Vec3d backwards) {
        Vec3d end = origin.add(backwards.multiply(PotionGunnerRules.BACKBLAST_LENGTH));
        HitResult hit = world.raycast(new RaycastContext(origin, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, gunner));
        return hit.getType() == HitResult.Type.MISS ? -1.0 : origin.distanceTo(hit.getPos());
    }

    private static List<PotionBackblastRules.Hit<ServerPlayerEntity>> lane(ServerWorld world, ServerPlayerEntity gunner,
                                                                         Vec3d origin, Vec3d backwards,
                                                                         double length) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        List<PotionBackblastRules.Hit<ServerPlayerEntity>> hits = new ArrayList<>();
        for (ServerPlayerEntity target : world.getPlayers()) {
            if (target == gunner
                    || !GameFunctions.isPlayerPlayingAndAlive(target)
                    || !GameFunctions.isPlayerAliveAndSurvival(target)
                    || SparkTraitsApi.isLastEscapeActive(target)) {
                continue;
            }
            Box box = target.getBoundingBox();
            double distance = PotionBackblastRules.hitDistance(origin, backwards, length, box);
            if (distance < 0.0
                    || !SparkFactionApi.canAffectPlayer(gunner, target, SparkDlcDeathReasons.POTION_BACKBLAST, game)) {
                continue;
            }
            Vec3d sight = PotionBackblastRules.sightPoint(origin, backwards, distance, box);
            hits.add(new PotionBackblastRules.Hit<>(target, distance,
                    SeekerDamageRules.segmentClear(world, origin, sight, gunner)));
        }
        return hits;
    }

    /** Flame and smoke along the lane plus a whoosh for everyone nearby, hit or not. / 沿通道的火焰与烟雾，以及附近所有人可闻的呼啸声，无论是否命中。 */
    private static void present(ServerWorld world, ServerPlayerEntity gunner, Vec3d origin, Vec3d backwards,
                                double length) {
        world.playSound(null, gunner.getX(), gunner.getEyeY(), gunner.getZ(), SoundEvents.ENTITY_BLAZE_SHOOT,
                SoundCategory.PLAYERS, 1.5F, 0.7F);
        for (double travelled = PARTICLE_STEP; travelled <= length; travelled += PARTICLE_STEP) {
            Vec3d point = origin.add(backwards.multiply(travelled));
            world.spawnParticles(ParticleTypes.FLAME, point.x, point.y, point.z, 2, 0.08, 0.08, 0.08, 0.02);
            world.spawnParticles(ParticleTypes.LARGE_SMOKE, point.x, point.y, point.z, 1, 0.12, 0.12, 0.12, 0.01);
        }
    }
}
