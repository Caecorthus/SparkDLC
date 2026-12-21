package dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsService;
import dev.caecorthus.sparkdlc.net.FireDeathRayC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-side activation and firing path for Murderous Witch's Death Ray. The server still decides every hit, but along
 * the aim captured when the key was pressed and against lag-compensated target volumes; blocks and Seeker devices
 * still clip the ray on the server.
 * 杀意魔女“死亡射线”的服务端开启与发射流程。命中仍全部由服务端判定，但沿按键瞬间捕获的朝向、针对延迟补偿后的目标体积；
 * 射线仍在服务端被方块与搜寻者设备截断。
 */
public final class MurderousWitchDeathRayService {
    private static final DustParticleEffect PARTICLE = new DustParticleEffect(
            new Vector3f(1.0f, 0.02f, 0.02f),
            MurderousWitchDeathRayRules.PARTICLE_SCALE
    );

    private MurderousWitchDeathRayService() {
    }

    /**
     * Exactly ACTIVE (owner 2026-11), like the newer roles: Wathe's {@code isRunning()} and
     * {@code isPlayerPlayingAndAlive} stay true during the post-win STOPPING fade, when the ray must neither open, fire
     * nor stay armed.
     * 必须恰为 ACTIVE（所有者 2026-11），与较新的职业一致：Wathe 的 {@code isRunning()} 与 {@code isPlayerPlayingAndAlive}
     * 在胜负已定后的 STOPPING 淡出期间仍为真，而此时射线既不得开启、发射，也不得保持待发。
     */
    private static boolean roundActive(GameWorldComponent game) {
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    public static WitchSkillUseResult use(WitchSkillUseContext context) {
        if (!MurderousWitchDeathRayRules.canSelect(context.role()) || !roundActive(context.gameComponent())) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.unavailable");
        }
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(context.player());
        if (component.hasActiveDeathRay()) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.death_ray.active");
        }
        if (!component.spendMana(MurderousWitchDeathRayRules.MANA_COST)) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.not_enough_mana");
        }

        component.beginDeathRayWindow(
                MurderousWitchDeathRayRules.WINDOW_TICKS,
                MurderousWitchDeathRayRules.MAX_CHARGES
        );
        return WitchSkillUseResult.successAfterActiveWindow(
                MurderousWitchDeathRayRules.COOLDOWN_TICKS,
                "message.sparkdlc.skill.death_ray.activated"
        );
    }

    public static boolean fire(ServerPlayerEntity caster, FireDeathRayC2SPacket payload) {
        // Only the click-specific firing receiver is gated (Last Escape, cuffed hands); the independent skill key is
        // unchanged. / 仅拦截点击触发的发射入口（绝境逃脱、被铐的双手），不改变独立技能键。
        if (SparkTraitsApi.isKillerInteractionBlocked(caster) || HandcuffsService.refusesHands(caster)) {
            return false;
        }
        ServerWorld world = caster.getServerWorld();
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);
        if (!MurderousWitchDeathRayRules.canSelect(gameComponent.getRole(caster))
                || !roundActive(gameComponent)
                || !GameFunctions.isPlayerPlayingAndAlive(caster)) {
            return false;
        }

        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(caster);
        if (!component.hasActiveDeathRay()) {
            return false;
        }

        Vec3d start = caster.getEyePos();
        // The client aim only picks the direction; payloads without aim fall back to the server rotation.
        // 客户端朝向只决定方向；不带朝向的载荷回退到服务端朝向。
        Vec3d direction = payload.hasAim()
                ? MurderousWitchDeathRayRules.aimDirection(payload.yaw(), payload.pitch())
                : MurderousWitchDeathRayRules.normalize(caster.getRotationVec(1.0f));
        if (direction == Vec3d.ZERO) {
            return false;
        }

        world.playSound(
                null,
                caster.getX(),
                caster.getEyeY(),
                caster.getZ(),
                SoundEvents.BLOCK_BEACON_ACTIVATE,
                SoundCategory.PLAYERS,
                1.0f,
                1.35f
        );
        // Seeker seam: the piercing ray stops at the nearest Seeker device on it, which breaks; players behind it are
        // spared and the particles end there.
        // 搜寻者接缝：穿透射线止于其上最近的搜寻者设备并将其打坏；其后的玩家不受影响，粒子也止于该处。
        double visibleDistance = SeekerDeviceHits.onDeathRayFired(caster, start, direction, visibleRayDistance(world, caster, start, direction));
        // Magician seam: every puppet on the visible ray ends; puppets never cut the piercing ray, like players.
        // 魔术师接缝：可见射线上的所有皮套都会结束；皮套与玩家一样不会截断穿透射线。
        MagicianPuppetHits.onDeathRayFired(caster, start, direction, visibleDistance);
        spawnRayParticles(world, start, direction, visibleDistance);
        RangedSmokeCarve.ray(world, start, start.add(direction.multiply(visibleDistance))); // BEAR: ray tunnel / 射线通道
        // Raven Form seam: every crow on the visible ray adds its owner, struck below with the pierced players; the
        // ray hit the crow, not the owner's body, so even on the body-health pool the owner is killed outright, while
        // a pierced player there takes a body hit (strike).
        // 化鸦接缝：可见射线上的每只乌鸦加入其主人，与被贯穿的玩家一起在下方受击；射线击中的是乌鸦而非主人的身体，因此即使在
        // 部位血量池上主人也直接被击杀，而被贯穿的玩家在那里承受部位受击（strike）。
        List<ServerPlayerEntity> bodies = findTargets(caster, start, direction, visibleDistance);
        Vec3d end = start.add(direction.multiply(visibleDistance));
        for (ServerPlayerEntity target : BlackRavenCrowHits.withPiercedCrows(caster, start, direction, visibleDistance,
                MurderousWitchDeathRayRules.TARGET_BOX_EXPANSION, bodies,
                MurderousWitchDeathRayRules::intersectsRay)) {
            if (VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(caster, target)) {
                strike(caster, target, start, end, !bodies.contains(target));
            }
        }
        consumeCharge(component);
        return true;
    }

    /**
     * The ray's blow on one player on its line, one attack in both modes through {@code Attacks.strike} (2026-12-03,
     * mode parity). Where the body-health pool covers a player whose body the ray crossed,
     * the part of that player the ray {@code start → end} strikes (lag-compensated for the caster, as the targeting
     * is) takes {@link MurderousWitchDeathRayRules#DAMAGE} through the armour over it, from the caster's eyes, and the
     * old kill runs only if that leaves the pool lethal; each player on the line is a hit of its own, so a shield
     * that takes one player's hit stops nothing for the next. Nothing of the skill depends on a kill (mana and the
     * charge are paid at the press and the shot). Elsewhere (health mode off, a player outside the round) and for a
     * Raven Form crow's owner the ray reached only through the crow ({@code standIn}) the old kill runs as it always
     * did.
     * 射线对其路径上一名玩家的一击，两种模式下都是经 {@code Attacks.strike} 的一次攻击（2026-12-03，模式互通）。部位血量池覆盖身体
     * 被射线穿过的玩家时，射线 {@code start → end} 击中的该玩家部位（与瞄准
     * 一样按施法者做延迟补偿）经其上护甲承受 {@link MurderousWitchDeathRayRules#DAMAGE}，来源为施法者的眼睛，只有血量池因此
     * 致死才执行原有的击杀；路径上的每名玩家各是一次独立受击，因此接下某名玩家那一击的护盾不会替下一名玩家挡下任何东西。技能的
     * 任何东西都不依赖击杀（魔力与充能在按键与发射时已支付）。其余情况（血量模式关闭、玩家不在对局中）以及射线只是经由乌鸦才
     * 触及的化鸦乌鸦主人（{@code standIn}）照旧执行原有的击杀。
     */
    private static void strike(ServerPlayerEntity caster, ServerPlayerEntity target, Vec3d start, Vec3d end,
                               boolean standIn) {
        Runnable kill = () -> GameFunctions.killPlayer(target, true, caster, SparkDlcDeathReasons.PIERCED_BY_RAY);
        ServerWorld world = target.getServerWorld();
        // A source with the caster as attacker and no direct source: never read as the caster's own hand-held blow.
        // 以施法者为攻击者、没有直接来源的伤害来源：绝不会被当作施法者亲手的一击。
        Attacks.strike(BodyHit
                .of(target, world.getDamageSources().create(DamageTypes.PLAYER_ATTACK, null, caster), caster,
                        SparkDlcDeathReasons.PIERCED_BY_RAY)
                .onRay(caster, start, end, MurderousWitchDeathRayRules.DAMAGE)
                .outright(standIn)
                .build(), kill);
    }

    public static void tickWindow(ServerPlayerEntity player, WitchPlayerComponent component) {
        if (component.getDeathRayTicks() <= 0 && component.getDeathRayCharges() <= 0) {
            return;
        }
        // Leaving ACTIVE closes an armed window like losing the role or dying does. / 离开 ACTIVE 会像失去职业或死亡一样关闭待发窗口。
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (!MurderousWitchDeathRayRules.canSelect(game.getRole(player))
                || !roundActive(game) || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            component.resetDeathRayWindowState();
            component.clearDeferredCooldownState();
            component.sync();
            return;
        }

        if (component.getDeathRayTicks() > 0) {
            component.decrementDeathRayTicks();
        }
        if (component.getDeathRayTicks() <= 0 || component.getDeathRayCharges() <= 0) {
            finishWindow(component);
            return;
        }
        if (component.getDeathRayTicks() % 20 == 0) {
            component.sync();
        }
    }

    private static void consumeCharge(WitchPlayerComponent component) {
        if (!component.hasActiveDeathRay()) {
            return;
        }
        if (component.decrementDeathRayCharges() <= 0) {
            finishWindow(component);
            return;
        }
        component.sync();
    }

    private static void finishWindow(WitchPlayerComponent component) {
        component.finishDeathRayWindowState(MurderousWitchDeathRayRules.COOLDOWN_TICKS);
        component.sync();
    }

    static List<ServerPlayerEntity> findTargets(
            ServerPlayerEntity caster,
            Vec3d start,
            Vec3d direction,
            double visibleDistance
    ) {
        List<ServerPlayerEntity> targets = new ArrayList<>();
        for (ServerPlayerEntity target : caster.getServerWorld().getPlayers()) {
            if (caster.getUuid().equals(target.getUuid())
                    || !VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(caster, target)
                    || GameFunctions.isPlayerSpectatingOrCreative(target)) {
                continue;
            }
            List<Box> volumes = PlayerHitboxHistory.hitVolumes(
                    caster, target, MurderousWitchDeathRayRules.TARGET_BOX_EXPANSION);
            if (MurderousWitchDeathRayRules.intersectsRay(start, direction, volumes, visibleDistance)) {
                targets.add(target);
            }
        }
        return targets;
    }

    static double visibleRayDistance(ServerWorld world, ServerPlayerEntity caster, Vec3d start, Vec3d direction) {
        Vec3d end = start.add(direction.multiply(MurderousWitchDeathRayRules.RANGE_BLOCKS));
        BlockHitResult hitResult = world.raycast(new RaycastContext(
                start,
                end,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                caster
        ));
        if (hitResult.getType() == HitResult.Type.MISS) {
            return MurderousWitchDeathRayRules.RANGE_BLOCKS;
        }
        return Math.max(0.0, Math.min(MurderousWitchDeathRayRules.RANGE_BLOCKS, start.distanceTo(hitResult.getPos())));
    }

    private static void spawnRayParticles(ServerWorld world, Vec3d start, Vec3d direction, double visibleDistance) {
        double maxDistance = Math.max(0.0, Math.min(MurderousWitchDeathRayRules.RANGE_BLOCKS, visibleDistance));
        double distance = 0.0;
        while (distance <= maxDistance) {
            Vec3d point = start.add(direction.multiply(distance));
            world.spawnParticles(PARTICLE, point.x, point.y, point.z, 1, 0.0, 0.0, 0.0, 0.0);
            distance += MurderousWitchDeathRayRules.PARTICLE_STEP_BLOCKS;
        }
        if (maxDistance > 0.0) {
            Vec3d point = start.add(direction.multiply(maxDistance));
            world.spawnParticles(PARTICLE, point.x, point.y, point.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
