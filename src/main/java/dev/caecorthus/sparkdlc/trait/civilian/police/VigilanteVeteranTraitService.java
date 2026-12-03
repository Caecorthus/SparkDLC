package dev.caecorthus.sparkdlc.trait.civilian.police;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.item.gun.WatheGunRules;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveConsequenceService;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionFakeKillCooldowns;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import dev.doctor4t.wathe.util.GunDropPayload;
import dev.doctor4t.wathe.util.Scheduler;
import dev.doctor4t.wathe.util.ShootMuzzleS2CPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import dev.caecorthus.sparkdlc.SparkDLC;

/**
 * Shared rules for police-category gun traits and Veteran-only traits.
 * 警职类别枪械天赋与老兵专属天赋的共享规则入口，避免影响其他角色或阵营翻转逻辑。
 */
public final class VigilanteVeteranTraitService {
    /** Heavy Artillery as a repeat of the protections. Not saved, not on the wire. / 重炮手作为保护登记表中的一条重复规则。不保存，也不上线路。 */
    public static final Identifier HEAVY_ARTILLERY_REPEAT = SparkDLC.id("heavy_artillery");

    public static final double REVOLVER_RANGE = 30.0;
    public static final double DERRINGER_RANGE = 7.0;
    public static final double MARKSMAN_RANGE_MULTIPLIER = 1.3;
    public static final double HEAVY_ARTILLERY_RANGE = 5.0;
    public static final double NIKO_GUN_RANGE = 300.0;
    public static final int NIKO_REVOLVER_COOLDOWN_TICKS = GameConstants.getInTicks(1, 0);
    public static final int NIKO_BURST_INTERVAL_TICKS = 2;
    public static final int NIKO_BURST_SHOTS = 3;
    public static final int NIKO_NIGHT_VISION_TICKS = 240;
    public static final float NIKO_REVOLVER_RECOIL_MULTIPLIER = 0.1f;
    public static final float FAST_RELOAD_MULTIPLIER = 0.7f;
    public static final float WELL_TRAINED_DRAIN_MULTIPLIER = 0.7f;
    private static final int NIKO_REPEAT_SHOT_PUNISHMENT_DELAY_TICKS = 4;
    private static final int NIKO_NIGHT_VISION_AMPLIFIER = 0;
    private static final int NIKO_NIGHT_VISION_TOLERANCE_TICKS = 5;
    /** The Savior pistol, matched by id because the item used to live in another jar.
     *  救世主手枪，按 id 匹配，因为该物品曾位于另一个 jar。 */
    private static final Identifier SAVIOR_PISTOL_ID = Identifier.of("sparkdlc", "savior_pistol");
    /** The pistol kills with its own death reason instead of {@code wathe:gun_shot}; Heavy Artillery counts both.
     *  手枪用自己的死因而非 {@code wathe:gun_shot} 击杀；重炮手对两者都算数。 */
    private static final Identifier SAVIOR_PISTOL_DEATH_REASON = Identifier.of("sparkdlc", "savior_pistol_kill");
    private static final Map<UUID, NikoNightVisionState> NIKO_NIGHT_VISION = new HashMap<>();
    /**
     * The Wathe gun shot being landed on the body-health pool on this thread ({@link #landGunShot}), the one hit
     * Heavy Artillery may repeat. / 本线程上正在落到部位血量池上的 Wathe 枪击（{@link #landGunShot}），即重炮手唯一可以重复的受击。
     */
    private static final ThreadLocal<BodyHit> HEAVY_ARTILLERY_HIT = new ThreadLocal<>();

    private VigilanteVeteranTraitService() {
    }

    public enum NikoNightVisionAction {
        APPLY,
        REMOVE,
        CLEAR_MARKER,
        KEEP
    }

    enum NikoRepeatShotPunishment {
        NONE(false),
        CUSTOM(false),
        PREVENT_GUN_PICKUP(true),
        KILL_SHOOTER(true);

        private final boolean attemptsBackfire;

        NikoRepeatShotPunishment(boolean attemptsBackfire) {
            this.attemptsBackfire = attemptsBackfire;
        }

        boolean attemptsBackfire() {
            return attemptsBackfire;
        }
    }

    public static void register() {
        GunShotCycles.register();
        ServerTickEvents.END_WORLD_TICK.register(VigilanteVeteranTraitService::tickWorld);
        // A reconnect re-derives ownership from the live effect, so the marker must not outlive the connection.
        // 重连后会依据实际效果重新判定归属，因此标记不能比连接存活更久。
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> NIKO_NIGHT_VISION.remove(handler.player.getUuid()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> NIKO_NIGHT_VISION.clear());
    }

    /** Selection and runtime gate for the gun police traits; see {@link PoliceRoleCategory}.
     *  枪械警类天赋的抽取与运行时判定入口，规则见 {@link PoliceRoleCategory}。 */
    public static boolean canSelectVigilanteTrait(Role role) {
        return PoliceRoleCategory.canReceiveGunPoliceTraits(role);
    }

    /** Selection and runtime gate for Niko: the gun police gate minus police that never fire a revolver (USEC, Savior).
     *  Niko 的抽取与运行时判定入口：枪械警职判定再排除不用左轮开火的警职（USEC、救世主）。 */
    public static boolean canSelectNikoTrait(Role role) {
        return PoliceRoleCategory.canReceiveNikoTrait(role);
    }

    public static boolean canSelectVeteranTrait(Role role) {
        return role == WatheRoles.VETERAN;
    }

    static Role runtimeVigilanteRole(Role role, boolean finalMomentLooseEnd) {
        return finalMomentLooseEnd && role == WatheRoles.LOOSE_END ? WatheRoles.VIGILANTE : role;
    }

    public static double gunRange(double baseRange, Role role, Collection<Identifier> traits) {
        return gunRange(baseRange, role, traits, false);
    }

    public static double gunRange(double baseRange, Role role, Collection<Identifier> traits, boolean sneaking) {
        return gunRange(baseRange, role, traits, sneaking, true);
    }

    /**
     * Niko's fixed range belongs to the guns in {@link #isNikoGun} ({@code nikoGun}); any other gun aimed through
     * Wathe's revolver ray keeps Marksman alone.
     * Niko 的固定射程只属于 {@link #isNikoGun} 中的枪（{@code nikoGun}）；其他借用 Wathe 左轮射线瞄准的枪只保留精确枪手。
     */
    public static double gunRange(
            double baseRange,
            Role role,
            Collection<Identifier> traits,
            boolean sneaking,
            boolean nikoGun
    ) {
        if (nikoGun && canUseNikoTrait(role, traits, sneaking)) {
            return NIKO_GUN_RANGE;
        }
        if (canUseVigilanteTrait(role, traits, PoliceTraits.MARKSMAN)) {
            return baseRange * MARKSMAN_RANGE_MULTIPLIER;
        }
        return baseRange;
    }

    /** Client aim and crosshair range; reads the held gun like the server check in {@link #serverGunTargetRange}.
     *  客户端瞄准与准星射程；与服务端校验 {@link #serverGunTargetRange} 一样按手持枪械判定。 */
    public static double gunRange(PlayerEntity player, double baseRange) {
        boolean nikoGun = player != null && isNikoGun(player.getMainHandStack().getItem());
        return gunRange(baseRange, roleOf(player), traitsOf(player), isSneaking(player), nikoGun);
    }

    /**
     * Guns that take Niko's sneaking range: the revolver, the derringer and the Savior pistol. The pistol
     * checks its target in its own server receiver, which asks {@link #serverGunTargetRange} through the public facade.
     * 享有 Niko 潜行射程的枪：左轮、德林加与救世主手枪。手枪的目标校验在其自身的服务端接收器中进行，
     * 由其经公共门面查询 {@link #serverGunTargetRange}。
     */
    private static boolean isNikoGun(Item item) {
        return item == WatheItems.REVOLVER || item == WatheItems.DERRINGER || isSaviorPistol(item);
    }

    /**
     * Guns on the revolver's cooldown rule (sneaking Niko pins 60 s, otherwise Fast Reload): the revolver and the
     * Savior pistol. The pistol never bursts, so a sneaking Niko shot is one 300-block shot for the same cooldown.
     * 适用左轮冷却规则（潜行 Niko 固定 60 秒，否则快速装填）的枪：左轮与救世主手枪。手枪不会连发，因此潜行 Niko
     * 的一枪是单发 300 格射击，冷却相同。
     */
    private static boolean hasRevolverCooldownRule(Item item) {
        return item == WatheItems.REVOLVER || isSaviorPistol(item);
    }

    /** Marksman-only range multiplier for other police weapons; never Niko's fixed range.
     *  供其他警用武器使用的精确枪手射程倍率，仅看精确枪手，绝不返回 Niko 固定射程。 */
    public static double marksmanRangeMultiplier(Role role, Collection<Identifier> traits) {
        return canUseVigilanteTrait(role, traits, PoliceTraits.MARKSMAN) ? MARKSMAN_RANGE_MULTIPLIER : 1.0;
    }

    /** Resolves the runtime police role and synced traits, so it is safe on both client and server.
     *  解析运行时警职与同步天赋，客户端与服务端均可安全调用。 */
    public static double marksmanRangeMultiplier(PlayerEntity player) {
        return marksmanRangeMultiplier(roleOf(player), traitsOf(player));
    }

    private static boolean isSaviorPistol(Item item) {
        return item != null && SAVIOR_PISTOL_ID.equals(Registries.ITEM.getId(item));
    }

    public static int fastReloadCooldown(Item item, int duration, Role role, Collection<Identifier> traits) {
        return fastReloadCooldown(hasRevolverCooldownRule(item), duration, role, traits, false);
    }

    public static int fastReloadCooldown(
            boolean revolver,
            int duration,
            Role role,
            Collection<Identifier> traits
    ) {
        return fastReloadCooldown(revolver, duration, role, traits, false);
    }

    /** Revolver and Savior pistol cooldown: sneaking Niko pins it to 60 s, otherwise Fast Reload shortens it.
     *  左轮与救世主手枪冷却：潜行 Niko 固定为 60 秒，否则由快速装填缩短。 */
    public static int fastReloadCooldown(
            boolean revolver,
            int duration,
            Role role,
            Collection<Identifier> traits,
            boolean sneaking
    ) {
        if (duration <= 0 || !revolver) {
            return duration;
        }
        if (canUseNikoTrait(role, traits, sneaking)) {
            return NIKO_REVOLVER_COOLDOWN_TICKS;
        }
        if (!canUseVigilanteTrait(role, traits, PoliceTraits.FAST_RELOAD)) {
            return duration;
        }
        return Math.max(1, (int) (duration * FAST_RELOAD_MULTIPLIER));
    }

    public static int fastReloadCooldown(Item item, int duration, PlayerEntity player) {
        if (!hasRevolverCooldownRule(item)) {
            return duration;
        }
        return fastReloadCooldown(true, duration, roleOf(player), traitsOf(player), isSneaking(player));
    }

    public static boolean shouldPreserveNikoRevolverCooldown(int duration, Role role, Collection<Identifier> traits, boolean sneaking) {
        return duration == NIKO_REVOLVER_COOLDOWN_TICKS && canUseNikoTrait(role, traits, sneaking);
    }

    public static boolean shouldPreserveNikoRevolverCooldown(int duration, PlayerEntity player) {
        return shouldPreserveNikoRevolverCooldown(duration, roleOf(player), traitsOf(player), isSneaking(player));
    }

    public static boolean shouldPreserveNikoRevolverCooldown(Item item, int duration, PlayerEntity player) {
        return hasRevolverCooldownRule(item) && shouldPreserveNikoRevolverCooldown(duration, player);
    }

    /**
     * Server-side target range of a shot with {@code item}: Niko's 300 blocks for a sneaking holder firing a gun in
     * {@link #isNikoGun}, otherwise the gun's own tolerance. Wathe's receiver gets it from {@code GunShootPayloadMixin};
     * other receivers ask {@code SparkTraitsApi.getServerGunTargetRange}.
     * 用 {@code item} 开枪时的服务端目标距离：潜行的 Niko 持有者使用 {@link #isNikoGun} 中的枪时为 300 格，否则为该枪自身
     * 的容差。Wathe 的接收器经 {@code GunShootPayloadMixin} 取得；其他接收器调用
     * {@code SparkTraitsApi.getServerGunTargetRange}。
     */
    public static double serverGunTargetRange(double originalRange, PlayerEntity player, Item item) {
        if (isNikoGun(item) && canUseNikoTrait(player)) {
            return NIKO_GUN_RANGE;
        }
        return originalRange;
    }

    public static float adjustedNikoRevolverRecoil(
            float recoil,
            boolean revolver,
            boolean coolingDown,
            boolean gameRunning,
            boolean playerPlayingAndAlive,
            Role role,
            Collection<Identifier> traits,
            boolean sneaking
    ) {
        if (shouldStartNikoRevolverBurst(revolver, coolingDown, gameRunning, playerPlayingAndAlive, role, traits, sneaking)) {
            return recoil * NIKO_REVOLVER_RECOIL_MULTIPLIER;
        }
        return recoil;
    }

    public static float adjustedNikoRevolverRecoil(float recoil, PlayerEntity player) {
        if (player == null || player.getWorld() == null) {
            return recoil;
        }
        return adjustedNikoRevolverRecoil(
                recoil,
                player.getMainHandStack().isOf(WatheItems.REVOLVER),
                player.getItemCooldownManager().isCoolingDown(WatheItems.REVOLVER),
                GameWorldComponent.KEY.get(player.getWorld()).isRunning(),
                !player.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(player),
                roleOf(player),
                traitsOf(player),
                isSneaking(player)
        );
    }

    public static boolean shouldStartNikoRevolverBurst(
            boolean revolver,
            boolean coolingDown,
            boolean gameRunning,
            boolean playerPlayingAndAlive,
            Role role,
            Collection<Identifier> traits,
            boolean sneaking
    ) {
        return revolver
                && !coolingDown
                && gameRunning
                && playerPlayingAndAlive
                && canUseNikoTrait(role, traits, sneaking);
    }

    public static boolean shouldContinueNikoRevolverBurst(
            boolean revolver,
            boolean gameRunning,
            boolean playerPlayingAndAlive,
            Role role,
            Collection<Identifier> traits,
            boolean sneaking
    ) {
        return revolver
                && gameRunning
                && playerPlayingAndAlive
                && canUseNikoTrait(role, traits, sneaking);
    }

    static NikoRepeatShotPunishment decideNikoRepeatShotPunishment(
            boolean victimIsEffectiveCivilian,
            ShouldPunishGunShooter.PunishResult eventResult,
            boolean shooterCreative,
            GameWorldComponent.ShootInnocentPunishment configuredPunishment
    ) {
        if (eventResult != null && eventResult.hasCustomPunishment()) {
            return NikoRepeatShotPunishment.CUSTOM;
        }
        if (!victimIsEffectiveCivilian
                || shooterCreative
                || (eventResult != null && !eventResult.shouldPunish())) {
            return NikoRepeatShotPunishment.NONE;
        }
        return configuredPunishment == GameWorldComponent.ShootInnocentPunishment.PREVENT_GUN_PICKUP
                ? NikoRepeatShotPunishment.PREVENT_GUN_PICKUP
                : NikoRepeatShotPunishment.KILL_SHOOTER;
    }

    public static boolean shouldStartNikoRevolverBurst(PlayerEntity player) {
        return player != null
                && !player.isSpectator()
                && player.getWorld() != null
                && player.getMainHandStack().isOf(WatheItems.REVOLVER)
                && !player.getItemCooldownManager().isCoolingDown(WatheItems.REVOLVER)
                && shouldStartNikoRevolverBurst(
                true,
                false,
                GameWorldComponent.KEY.get(player.getWorld()).isRunning(),
                GameFunctions.isPlayerPlayingAndAlive(player),
                roleOf(player),
                traitsOf(player),
                isSneaking(player)
        );
    }

    private static boolean shouldContinueNikoRevolverBurst(PlayerEntity player) {
        return player != null
                && !player.isSpectator()
                && player.getWorld() != null
                && shouldContinueNikoRevolverBurst(
                player.getMainHandStack().isOf(WatheItems.REVOLVER),
                GameWorldComponent.KEY.get(player.getWorld()).isRunning(),
                GameFunctions.isPlayerPlayingAndAlive(player),
                roleOf(player),
                traitsOf(player),
                isSneaking(player)
        );
    }

    public static boolean isHeavyArtilleryShot(
            Role role,
            Collection<Identifier> traits,
            Identifier deathReason,
            double distanceSquared
    ) {
        return (GameConstants.DeathReasons.GUN.equals(deathReason) || SAVIOR_PISTOL_DEATH_REASON.equals(deathReason))
                && distanceSquared <= HEAVY_ARTILLERY_RANGE * HEAVY_ARTILLERY_RANGE
                && canUseVigilanteTrait(role, traits, PoliceTraits.HEAVY_ARTILLERY);
    }

    public static boolean isHeavyArtilleryShot(
            ServerPlayerEntity shooter,
            ServerPlayerEntity victim,
            Identifier deathReason
    ) {
        return shooter != null
                && victim != null
                && shooter != victim
                && isHeavyArtilleryShot(roleOf(shooter), traitsOf(shooter), deathReason, shooter.squaredDistanceTo(victim));
    }

    public static boolean shouldRetryHeavyArtilleryDamage(boolean eligibleShot, boolean victimStillAlive) {
        return eligibleShot && victimStillAlive;
    }

    public static boolean shouldRetryHeavyArtilleryDamage(
            boolean eligibleShot,
            boolean victimStillAlive,
            boolean victimInJesterMomentTransition
    ) {
        return shouldRetryHeavyArtilleryDamage(eligibleShot, victimStillAlive)
                && !victimInJesterMomentTransition;
    }

    public static void killPlayerWithHeavyArtillery(
            ServerPlayerEntity victim,
            boolean spawnBody,
            ServerPlayerEntity shooter,
            Identifier deathReason
    ) {
        boolean eligibleShot = isHeavyArtilleryShot(shooter, victim, deathReason);
        GunShotCycles.observeTargetKill(shooter, victim,
                () -> GameFunctions.killPlayer(victim, spawnBody, shooter, deathReason));
        if (shouldRetryHeavyArtilleryDamage(
                eligibleShot,
                GameFunctions.isPlayerPlayingAndAlive(victim),
                isJesterMomentActiveOrTransitioning(victim)
        )) {
            GunShotCycles.observeTargetKill(shooter, victim,
                    () -> GameFunctions.killPlayer(victim, spawnBody, shooter, deathReason));
        }
    }

    /**
     * The target kill of a Wathe gun shot (the receiver's, or a Niko burst round) that the body-health pool takes:
     * {@code hit} (built by {@code item.gun}) lands with Wathe's own
     * {@code GameFunctions.killPlayer(victim, spawnBody, shooter, deathReason)} as its kill, preceded by
     * {@code beforeKill}; the whole landing is one target kill for the gun-cycle listeners (Emma), as the kill was.
     * Heavy Artillery is no second kill call here: inside this landing {@link #repeatsShieldedHit} lands once more a
     * hit a shield took whole (owner 2026-11-30), and a wound is never repeated. Returns what became of the hit.
     * 被部位血量池接下的 Wathe 枪击（接收器的一枪，或 Niko 连射的一发）的目标击杀：{@code hit}（由 {@code item.gun} 构造）以
     * Wathe 自己的 {@code GameFunctions.killPlayer(victim, spawnBody, shooter, deathReason)} 作为击杀落下，击杀之前先执行
     * {@code beforeKill}；对枪械循环监听者（艾玛）而言，整个落下过程就是一次目标击杀，与原先的击杀相同。这里的重炮手不是第二次
     * 击杀调用：在这次落下之内，{@link #repeatsShieldedHit} 让被护盾整个接下的受击再落一次（所有者 2026-11-30），伤势从不重复。
     * 返回这一击的结局。
     */
    public static AttackOutcome landGunShot(
            ServerPlayerEntity victim,
            boolean spawnBody,
            ServerPlayerEntity shooter,
            Identifier deathReason,
            BodyHit hit,
            Runnable beforeKill
    ) {
        AttackOutcome[] outcome = {AttackOutcome.VOIDED};
        GunShotCycles.observeTargetKill(shooter, victim, () -> {
            BodyHit outer = HEAVY_ARTILLERY_HIT.get();
            HEAVY_ARTILLERY_HIT.set(hit);
            try {
                outcome[0] = GunBodyShot.land(hit, () -> {
                    beforeKill.run();
                    GameFunctions.killPlayer(victim, spawnBody, shooter, deathReason);
                });
            } finally {
                if (outer == null) {
                    HEAVY_ARTILLERY_HIT.remove();
                } else {
                    HEAVY_ARTILLERY_HIT.set(outer);
                }
            }
        });
        return outcome[0];
    }

    /**
     * Heavy Artillery on the body-health pool, registered as a {@code attack.api.AttackRepeat} after Second Strike: a
     * Wathe gun shot ({@link #landGunShot}, the only hits it is asked about with a yes) that a shield took whole lands
     * once more when the shot is a Heavy Artillery shot ({@link #isHeavyArtilleryShot}: a gun police holder of the
     * trait, {@code wathe:gun_shot} or the Savior pistol's reason, within 5 blocks) and the victim is not in the
     * Jester's moment (the kill-time guard). This is the kill-time second {@code killPlayer} for the pool, where only
     * a shield, not a wound, keeps the victim alive. Other guns that kill with {@code wathe:gun_shot} (the AXMC, whose
     * Heavy Artillery is one more layer of pierce, the Bandit and Serial pistols, the shotgun) are never repeated,
     * as Heavy Artillery never covered them. With health mode off nothing asks this.
     * 部位血量池上的重炮手，作为 {@code attack.api.AttackRepeat} 注册在二次打击之后：一次被护盾整个接下的 Wathe 枪击
     * （{@link #landGunShot}，只有它的受击会得到“是”）在它是重炮手射击（{@link #isHeavyArtilleryShot}：持有该词条的枪械警职、
     * {@code wathe:gun_shot} 或救世主手枪的死因、5 格以内）且受害者不处于小丑时刻（击杀时的守卫）时再落一次。这就是击杀时第二次
     * {@code killPlayer} 在血量池上的形式：在血量池上，让受害者存活的只会是护盾，而不是伤势。其他以 {@code wathe:gun_shot} 击杀的枪
     * （重炮手为其多加一层穿透的 AXMC、强盗与连环杀手的手枪、霰弹枪）从不重复，重炮手原本也不覆盖它们。血量模式关闭时没有任何地方
     * 询问它。
     */
    public static boolean repeatsShieldedHit(Attack hit) {
        return hit == HEAVY_ARTILLERY_HIT.get()
                && isHeavyArtilleryShot(hit.killer(), hit.victim(), hit.deathReason())
                && !isJesterMomentActiveOrTransitioning(hit.victim());
    }

    private static boolean isJesterMomentActiveOrTransitioning(ServerPlayerEntity victim) {
        if (victim == null || victim.getWorld() == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (!game.isRole(victim, Noellesroles.JESTER)) {
            return false;
        }
        JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(victim);
        // Heavy Artillery must not convert NoellesRoles' fake-death handoff into a real death.
        // 重炮不能把 NoellesRoles 的小丑假死交接阶段再次结算成真死亡。
        return jester.inPsychoMode || jester.isTransitioning();
    }

    public static float wellTrainedAdjustedMood(
            float currentMood,
            float proposedMood,
            Role role,
            Collection<Identifier> traits
    ) {
        if (proposedMood >= currentMood || !canUseVeteranTrait(role, traits, PoliceTraits.WELL_TRAINED)) {
            return proposedMood;
        }
        return currentMood - (currentMood - proposedMood) * WELL_TRAINED_DRAIN_MULTIPLIER;
    }

    public static float wellTrainedAdjustedMood(float currentMood, float proposedMood, PlayerEntity player) {
        // Runs in every player's mood tick: resolve the role only for a rising drain on a Well-Trained owner.
        // 每个玩家的理智 tick 都会执行：只有理智下降且拥有训练有素时才解析职业。
        if (proposedMood >= currentMood || player == null
                || !TraitPlayerComponent.KEY.get(player).hasActiveTrait(PoliceTraits.WELL_TRAINED)) {
            return proposedMood;
        }
        return wellTrainedAdjustedMood(currentMood, proposedMood, roleOf(player), traitsOf(player));
    }

    public static boolean ignoresLowMood(Role role, Collection<Identifier> traits) {
        return canUseVeteranTrait(role, traits, PoliceTraits.WELL_TRAINED);
    }

    public static boolean ignoresLowMood(PlayerEntity player) {
        return ignoresLowMood(roleOf(player), traitsOf(player));
    }

    public static boolean shouldRefreshNikoNightVision(
            boolean playerPlayingAndAlive,
            Role role,
            Collection<Identifier> traits,
            boolean sneaking
    ) {
        return playerPlayingAndAlive && canUseNikoTrait(role, traits, sneaking);
    }

    public static NikoNightVisionAction nextNikoNightVisionAction(
            boolean eligible,
            boolean ownedByNiko,
            int currentNightVisionDurationTicks,
            int currentNightVisionAmplifier,
            long currentWorldTick,
            long ownedExpiresAtTick
    ) {
        boolean hasNightVision = currentNightVisionDurationTicks > 0;
        if (ownedByNiko && !hasNightVision) {
            return eligible ? NikoNightVisionAction.APPLY : NikoNightVisionAction.CLEAR_MARKER;
        }
        if (ownedByNiko && !matchesNikoOwnedNightVision(
                currentNightVisionDurationTicks,
                currentNightVisionAmplifier,
                currentWorldTick,
                ownedExpiresAtTick
        )) {
            return NikoNightVisionAction.CLEAR_MARKER;
        }
        if (!eligible) {
            return ownedByNiko && hasNightVision ? NikoNightVisionAction.REMOVE : NikoNightVisionAction.KEEP;
        }
        if (!hasNightVision) {
            return NikoNightVisionAction.APPLY;
        }
        if (!ownedByNiko) {
            return NikoNightVisionAction.KEEP;
        }
        if (currentNightVisionDurationTicks <= NIKO_NIGHT_VISION_TICKS / 2) {
            return NikoNightVisionAction.APPLY;
        }
        return NikoNightVisionAction.KEEP;
    }

    public static void scheduleNikoRevolverBurstRepeats(ServerPlayerEntity shooter) {
        if (!shouldStartNikoRevolverBurst(shooter)
                || !(shooter.getWorld() instanceof ServerWorld scheduledWorld)) {
            return;
        }
        GameWorldComponent scheduledGame = GameWorldComponent.KEY.get(scheduledWorld);
        GunShotCycles.Cycle cycle = GunShotCycles.current();
        // Repeat shots write no cooldown of their own; a Depression fake kill shortens the gun that fired the burst.
        // 连射不单独写冷却；若触发抑郁假死，缩短的是打出这轮连射的枪。
        Item burstWeapon = shooter.getMainHandStack().getItem();
        // Do not replay Wathe's full gun packet handler: it owns inventory, punishment, and cooldown side effects.
        // 不重复执行 Wathe 的完整枪械包处理；那里负责扣枪、惩罚和冷却，重复调用会扩大副作用。
        for (int shot = 1; shot < NIKO_BURST_SHOTS; shot++) {
            int repeatDelay = NIKO_BURST_INTERVAL_TICKS * shot;
            AtomicReference<Runnable> pendingPunishment = new AtomicReference<>();
            GunShotCycles.expectRepeat(cycle);
            Scheduler.schedule(
                    () -> GunShotCycles.runRepeat(cycle, () -> DepressionFakeKillCooldowns.withWeaponHint(burstWeapon,
                            () -> repeatNikoBurstShot(shooter, scheduledWorld, scheduledGame, pendingPunishment))),
                    repeatDelay
            );
            Scheduler.schedule(
                    () -> runNikoBurstContinuation(shooter, scheduledWorld, scheduledGame, pendingPunishment),
                    repeatDelay + NIKO_REPEAT_SHOT_PUNISHMENT_DELAY_TICKS
            );
        }
    }

    private static void repeatNikoBurstShot(
            ServerPlayerEntity shooter,
            ServerWorld scheduledWorld,
            GameWorldComponent scheduledGame,
            AtomicReference<Runnable> pendingPunishment
    ) {
        if (!isCurrentNikoBurstContext(shooter, scheduledWorld, scheduledGame)
                || !canContinueNikoBurst(shooter)) {
            return;
        }
        playNikoBurstFeedback(shooter);
        fireNikoRound(shooter, pendingPunishment);
    }

    /**
     * One Niko round as the server fires it: its own pick along the shooter's look ({@link #currentNikoGunTarget}),
     * then the round at that target. / 服务端打出的一发 Niko 补射：沿射手视线自行选靶（{@link #currentNikoGunTarget}），
     * 再对该目标结算这一发。
     */
    private static void fireNikoRound(ServerPlayerEntity shooter, AtomicReference<Runnable> pendingPunishment) {
        ServerPlayerEntity target = currentNikoGunTarget(shooter);
        if (target != null) {
            resolveNikoBurstShot(shooter, target, pendingPunishment);
        }
    }

    /** Mirrors only Wathe's per-hit punishment for synthetic Niko shots, not its packet side effects.
     *  Where the body-health pool covers the target, the round is one revolver shot on the part struck by the ray
     *  the server picked the target with ({@link #currentNikoGunTarget}: the shooter's look at tick delta 0, as
     *  {@code ProjectileUtil.getCollision} casts it), and the punishment decided before it is carried out only if the
     *  target died of it (owner 2026-11-30), the backfire being rolled then, after the target was shot.
     *  仅为 Niko 合成补发复用 Wathe 的单发命中惩罚，不重复执行完整枪械包副作用。部位血量池覆盖目标时，这一发是落在服务端选靶
     *  所用射线（{@link #currentNikoGunTarget}：射手在 tick 插值 0 处的视线，与 {@code ProjectileUtil.getCollision} 的投射相同）
     *  击中部位上的一枪左轮；在它之前决定的惩罚只在目标因它而死时执行（所有者 2026-11-30），走火骰也在目标中枪之后才掷。 */
    private static void resolveNikoBurstShot(
            ServerPlayerEntity shooter,
            ServerPlayerEntity target,
            AtomicReference<Runnable> pendingPunishment
    ) {
        GameWorldComponent game = GameWorldComponent.KEY.get(shooter.getWorld());
        ShouldPunishGunShooter.PunishResult eventResult = ShouldPunishGunShooter.EVENT.invoker()
                .shouldPunish(shooter, target);
        NikoRepeatShotPunishment punishment = decideNikoRepeatShotPunishment(
                EffectiveConsequenceService.shouldTreatGunVictimAsInnocent(
                        game.getRole(target),
                        TraitPlayerComponent.KEY.get(target).getActiveTraitIds()
                ),
                eventResult,
                shooter.isCreative(),
                game.getShootInnocentPunishment()
        );

        if (GunBodyShot.poolApplies(target, shooter, GameConstants.DeathReasons.GUN, false)) {
            // Decided above, while the target was alive (its traits are cleared by a death); carried out below only
            // on a death. The part is resolved along the very ray of the pick (the hit result's position is the
            // target's feet, not where the ray entered). / 上面的判定在目标存活时作出（死亡会清除其词条）；下面只在死亡
            // 时执行。部位沿选靶所用的同一条射线求解（命中结果的位置是目标的脚底，而不是射线进入之处）。
            Vec3d eyes = shooter.getEyePos();
            AttackOutcome outcome = landGunShot(target, true, shooter, GameConstants.DeathReasons.GUN,
                    GunBodyShot.along(shooter, target, GameConstants.DeathReasons.GUN,
                            WatheGunRules.REVOLVER_SHOT_DAMAGE, eyes,
                            eyes.add(shooter.getRotationVec(0.0F).multiply(NIKO_GUN_RANGE))),
                    () -> {
                    });
            if (outcome.victimDied(target)) {
                punishNikoBurstShot(shooter, game, eventResult, punishment, pendingPunishment);
            } else if (outcome.landed()) {
                // Owner 2026-12-02: a target this round only wounded and who bleeds out of it costs the same, at
                // that death. The burst is long over by then, so what it would have left pending for its
                // continuation runs at once, on a shooter still playing and alive.
                // 所有者 2026-12-02：只被这一发打伤、之后因它流血而死的目标，在那次死亡时让射手付出同样的代价。届时连射早已
                // 结束，因此原本留给后续步骤的惩罚立即执行，且只作用于仍在局中存活的射手。
                BodyConditions.oweOnBleedOut(shooter, target, () -> {
                    if (!GameFunctions.isPlayerPlayingAndAlive(shooter)) {
                        return;
                    }
                    AtomicReference<Runnable> late = new AtomicReference<>();
                    punishNikoBurstShot(shooter, game, eventResult, punishment, late);
                    Runnable left = late.get();
                    if (left != null) {
                        left.run();
                    }
                });
            }
            return;
        }
        if (punishNikoBurstShot(shooter, game, eventResult, punishment, pendingPunishment)) {
            return;
        }

        killPlayerWithHeavyArtillery(target, true, shooter, GameConstants.DeathReasons.GUN);
    }

    /**
     * The punishment of one Niko round, as Wathe's receiver decides it: a custom punishment or the gun drop is left
     * pending for the continuation; an innocent shooter's backfire kills the shooter at once. Returns whether the
     * shooter backfired. / 一发 Niko 补射的惩罚，与 Wathe 接收器的判定相同：自定义惩罚或缴枪留待后续执行；好人射手走火则立即
     * 击杀射手。返回射手是否走火。
     */
    private static boolean punishNikoBurstShot(
            ServerPlayerEntity shooter,
            GameWorldComponent game,
            ShouldPunishGunShooter.PunishResult eventResult,
            NikoRepeatShotPunishment punishment,
            AtomicReference<Runnable> pendingPunishment
    ) {
        if (punishment == NikoRepeatShotPunishment.CUSTOM) {
            pendingPunishment.set(eventResult::executeCustomPunishment);
        } else if (punishment.attemptsBackfire()) {
            if (game.isInnocent(shooter) && shooter.getRandom().nextFloat() <= game.getBackfireChance()) {
                // A shooter the target's kill already took is not killed again (KillPlayer.BEFORE would still be asked).
                // 已被目标的击杀带走的射手不再被击杀一次（否则 KillPlayer.BEFORE 仍会被询问）。
                if (GameFunctions.isPlayerPlayingAndAlive(shooter)) {
                    GameFunctions.killPlayer(shooter, true, shooter, GameConstants.DeathReasons.GUN_BACKFIRE);
                }
                return true;
            }
            pendingPunishment.set(() -> executeNikoRepeatShotPunishment(shooter, game, punishment));
        }
        return false;
    }

    private static void runNikoBurstContinuation(
            ServerPlayerEntity shooter,
            ServerWorld scheduledWorld,
            GameWorldComponent scheduledGame,
            AtomicReference<Runnable> pendingPunishment
    ) {
        Runnable punishment = pendingPunishment.getAndSet(null);
        if (punishment != null && isCurrentNikoBurstContext(shooter, scheduledWorld, scheduledGame)) {
            punishment.run();
        }
    }

    private static boolean isCurrentNikoBurstContext(
            ServerPlayerEntity shooter,
            ServerWorld scheduledWorld,
            GameWorldComponent scheduledGame
    ) {
        return scheduledWorld.getServer().getPlayerManager().getPlayer(shooter.getUuid()) == shooter
                && shooter.getWorld() == scheduledWorld
                && GameWorldComponent.KEY.get(scheduledWorld) == scheduledGame
                && scheduledGame.isRunning()
                && !shooter.isSpectator()
                && GameFunctions.isPlayerPlayingAndAlive(shooter);
    }

    private static void executeNikoRepeatShotPunishment(
            ServerPlayerEntity shooter,
            GameWorldComponent game,
            NikoRepeatShotPunishment punishment
    ) {
        if (!shooter.getInventory().contains(stack -> stack.isIn(WatheItemTags.GUNS))) {
            return;
        }
        shooter.getInventory().remove(
                stack -> stack.isOf(WatheItems.REVOLVER),
                1,
                shooter.getInventory()
        );
        if (game.canUseKillerFeatures(shooter)) {
            return;
        }

        ItemEntity droppedGun = shooter.dropItem(WatheItems.REVOLVER.getDefaultStack(), false, false);
        if (droppedGun != null) {
            droppedGun.setPickupDelay(10);
            droppedGun.setThrower(shooter);
        }
        ServerPlayNetworking.send(shooter, new GunDropPayload());
        PlayerMoodComponent.KEY.get(shooter).setMood(0);
        game.addToPreventGunPickup(shooter);
        if (game.isInnocent(shooter) && punishment == NikoRepeatShotPunishment.KILL_SHOOTER) {
            GameFunctions.killPlayer(shooter, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
        }
    }

    private static boolean canContinueNikoBurst(ServerPlayerEntity shooter) {
        return shooter != null && shooter.getWorld() instanceof ServerWorld && shouldContinueNikoRevolverBurst(shooter);
    }

    private static ServerPlayerEntity currentNikoGunTarget(ServerPlayerEntity shooter) {
        if (ProjectileUtil.getCollision(
                shooter,
                entity -> entity instanceof ServerPlayerEntity target
                        && target != shooter
                        && GameFunctions.isPlayerAliveAndSurvival(target)
                        && GameFunctions.isPlayerPlayingAndAlive(target),
                NIKO_GUN_RANGE
        ) instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayerEntity target) {
            return target;
        }
        return null;
    }

    private static void playNikoBurstFeedback(ServerPlayerEntity shooter) {
        shooter.getWorld().playSound(
                null,
                shooter.getX(),
                shooter.getEyeY(),
                shooter.getZ(),
                WatheSounds.ITEM_REVOLVER_SHOOT,
                SoundCategory.PLAYERS,
                5.0f,
                1.0f + shooter.getRandom().nextFloat() * 0.1f - 0.05f
        );
        ShootMuzzleS2CPayload payload = new ShootMuzzleS2CPayload(shooter.getUuidAsString());
        for (ServerPlayerEntity tracking : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(tracking, payload);
        }
        ServerPlayNetworking.send(shooter, payload);
    }

    private static void tickWorld(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game == null || !game.isRunning()) {
            clearNikoNightVision(world);
            return;
        }
        long worldTick = world.getTime();
        for (ServerPlayerEntity player : world.getPlayers()) {
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(player);
            // Without a Niko-owned effect to maintain, only a sneaking Niko owner can need any work.
            // 没有需要维护的 Niko 夜视时，只有潜行中的 Niko 持有者才可能需要处理。
            if (!NIKO_NIGHT_VISION.containsKey(player.getUuid())
                    && !(player.isSneaking() && traits.hasActiveTrait(PoliceTraits.NIKO))) {
                continue;
            }
            boolean eligible = shouldRefreshNikoNightVision(
                    GameFunctions.isPlayerPlayingAndAlive(player),
                    roleOf(player),
                    traits.getActiveTraitIds(),
                    player.isSneaking()
            );
            syncNikoNightVision(player, eligible, worldTick);
        }
    }

    private static void syncNikoNightVision(ServerPlayerEntity player, boolean eligible, long worldTick) {
        UUID playerUuid = player.getUuid();
        NikoNightVisionState state = NIKO_NIGHT_VISION.get(playerUuid);
        StatusEffectInstance current = player.getStatusEffect(StatusEffects.NIGHT_VISION);
        int duration = current == null ? 0 : current.getDuration();
        int amplifier = current == null ? NIKO_NIGHT_VISION_AMPLIFIER : current.getAmplifier();
        long expiresAtTick = state == null ? 0L : state.expiresAtTick();
        NikoNightVisionAction action = nextNikoNightVisionAction(
                eligible,
                state != null,
                duration,
                amplifier,
                worldTick,
                expiresAtTick
        );
        if (action == NikoNightVisionAction.APPLY) {
            applyNikoNightVision(player, worldTick);
        } else if (action == NikoNightVisionAction.REMOVE) {
            player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            NIKO_NIGHT_VISION.remove(playerUuid);
        } else if (action == NikoNightVisionAction.CLEAR_MARKER) {
            NIKO_NIGHT_VISION.remove(playerUuid);
        }
    }

    private static void applyNikoNightVision(ServerPlayerEntity player, long worldTick) {
        player.addStatusEffect(new StatusEffectInstance(
                StatusEffects.NIGHT_VISION,
                NIKO_NIGHT_VISION_TICKS,
                NIKO_NIGHT_VISION_AMPLIFIER,
                false,
                false,
                true
        ));
        NIKO_NIGHT_VISION.put(player.getUuid(), new NikoNightVisionState(worldTick + NIKO_NIGHT_VISION_TICKS));
    }

    private static void clearNikoNightVision(ServerWorld world) {
        // Unowned night vision is always kept, so there is nothing to clear without a marker.
        // 非 Niko 持有的夜视总是保留，因此没有标记时无需清理。
        if (NIKO_NIGHT_VISION.isEmpty()) {
            return;
        }
        long worldTick = world.getTime();
        for (ServerPlayerEntity player : world.getPlayers()) {
            syncNikoNightVision(player, false, worldTick);
        }
    }

    private static boolean matchesNikoOwnedNightVision(
            int currentNightVisionDurationTicks,
            int currentNightVisionAmplifier,
            long currentWorldTick,
            long ownedExpiresAtTick
    ) {
        if (currentNightVisionDurationTicks <= 0 || currentNightVisionAmplifier != NIKO_NIGHT_VISION_AMPLIFIER) {
            return false;
        }
        long expectedRemainingTicks = ownedExpiresAtTick - currentWorldTick;
        if (expectedRemainingTicks <= 0) {
            return false;
        }
        // Only remove effects that still match Niko's own refresh window.
        // 只移除仍匹配 Niko 刷新窗口的夜视，避免误删关灯、金酒、人鱼等来源。
        return Math.abs(currentNightVisionDurationTicks - expectedRemainingTicks) <= NIKO_NIGHT_VISION_TOLERANCE_TICKS;
    }

    private static boolean canUseNikoTrait(PlayerEntity player) {
        return canUseNikoTrait(roleOf(player), traitsOf(player), isSneaking(player));
    }

    private static boolean canUseNikoTrait(Role role, Collection<Identifier> traits, boolean sneaking) {
        return sneaking && canSelectNikoTrait(role) && safeTraits(traits).contains(PoliceTraits.NIKO);
    }

    private static boolean canUseVigilanteTrait(Role role, Collection<Identifier> traits, Identifier traitId) {
        return canSelectVigilanteTrait(role) && safeTraits(traits).contains(traitId);
    }

    private static boolean canUseVeteranTrait(Role role, Collection<Identifier> traits, Identifier traitId) {
        return canSelectVeteranTrait(role) && safeTraits(traits).contains(traitId);
    }

    private static Role roleOf(PlayerEntity player) {
        if (player == null || player.getWorld() == null) {
            return null;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        return runtimeVigilanteRole(role, LastStandFinalMomentService.isFinalMomentLooseEnd(player));
    }

    private static Collection<Identifier> traitsOf(PlayerEntity player) {
        if (player == null) {
            return List.of();
        }
        return TraitPlayerComponent.KEY.get(player).getActiveTraitIds();
    }

    private static boolean isSneaking(PlayerEntity player) {
        return player != null && player.isSneaking();
    }

    private static Collection<Identifier> safeTraits(Collection<Identifier> traits) {
        return traits == null ? List.of() : traits;
    }

    private record NikoNightVisionState(long expiresAtTick) {
    }
}
