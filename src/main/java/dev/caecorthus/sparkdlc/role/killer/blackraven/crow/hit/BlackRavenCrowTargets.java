package dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDamageRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceRaycast;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEndReason;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEntity;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowSessions;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneWeaponHits;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackManager;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server queries every crow hit entry shares, and the owner substitution that lets a weapon's own player path kill the
 * Black Raven. Server thread only.
 * 所有乌鸦命中入口共用的服务端查询，以及让武器自身的玩家路径处死黑羽鸦的“主人替身”机制。仅服务端线程。
 *
 * <p>Owner substitution (stable contract): a weapon whose victim pick found a crow hands its player code the crow's
 * owner ({@link #substitute}) instead of a separate kill, so every rule that weapon applies to a player victim runs
 * unchanged on the Black Raven: Wathe's innocent-shot punishment (小脑), backfire and mood loss, the USEC, Swordfish
 * and Mighty Force misfire rules, faction vetoes, Vendetta isolation, Judge attribution, rewards and records. The
 * substitution only remembers the crow for this server tick; when that weapon then attacks the owner, the kill link
 * ({@link #answer}, an immunity that never voids; its classic hook is {@code mixin/role/killer/blackraven/
 * BlackRavenCrowKillLinkMixin} at the HEAD of the 5-argument {@code killPlayer}) first ends the session with
 * {@code CROW_KILLED}, exactly the first half of {@link BlackRavenCrowSessions#killOwnerVia}; the attack itself is the
 * weapon's (struck outright: a crow dies of one blow), and the corpse lies at the body. A substitution no attack
 * reaches (a backfire, a refused target) expires at the end of the tick.
 * Weapons without a reusable player path (the bat, sphere blasts, API-routed guns) call {@code killOwnerVia} directly.
 * 主人替身（稳定契约）：武器在选取受害者时找到乌鸦，就把乌鸦的主人交给其玩家代码（{@link #substitute}），而不另行击杀，
 * 因此该武器对玩家受害者施加的每条规则都原样作用于黑羽鸦：Wathe 误杀惩罚（小脑）、走火与理智损失，USEC、剑鱼与巨力的误杀规则，
 * 阵营否决、复仇者隔离、审判官归因、奖励与记录。替身只在本服务端刻内记住乌鸦；随后该武器攻击主人时，击杀链接（{@link #answer}，
 * 从不判无效的免疫；其原模式钩子是 5 参数 {@code killPlayer} HEAD 处的 {@code mixin/role/killer/blackraven/BlackRavenCrowKillLinkMixin}）
 * 先以 {@code CROW_KILLED} 结束会话，正是 {@link BlackRavenCrowSessions#killOwnerVia} 的前半段；攻击本身属于武器（直接击杀：乌鸦
 * 一击即死），尸体位于本体处。没有任何攻击到达的替身（走火、目标被拒）在本刻结束时失效。没有可复用玩家路径的武器（球棒、球形爆炸、经 API 转入的枪械）
 * 直接调用 {@code killOwnerVia}。</p>
 */
public final class BlackRavenCrowTargets {
    /**
     * The kill link as a protection (an immunity that never voids, {@link #answer}). Not saved, not on the wire.
     * 击杀链接作为一项保护（从不判无效的免疫，{@link #answer}）。不保存，也不上线路。
     */
    public static final Identifier KILL_LINK_PROTECTION = SparkDLC.id("raven_crow_kill_link");

    /** Search padding around a segment, covering every crow box it can touch. / 线段搜索外扩量。 */
    private static final double SEARCH_PADDING = 1.0;
    /** Pending kill links: owner UUID → the substituted crow, valid for one server tick. / 待生效的击杀链接，仅本刻有效。 */
    private static final Map<UUID, Substitution> SUBSTITUTIONS = new HashMap<>();
    /**
     * Victims of every attack inside an open blast scope (the Wathe grenade's own loop, and on the body-health pool the
     * rays it landed ahead), or null. / 处于打开的爆炸作用域（Wathe 手雷自身的循环，以及在部位血量池上提前落下的射线）内时，
     * 所有攻击的受害者；否则为 null。
     */
    private static @Nullable Set<UUID> blastAttempts;
    private static boolean registered;

    /** A live crow some attacker may hit, with its live owner. / 某攻击者可命中的存活乌鸦及其在线主人。 */
    public record Target(BlackRavenCrowEntity crow, ServerPlayerEntity owner) {
    }

    /** A crow on a ray, with the squared distance where the ray enters it. / 射线上的乌鸦及射线进入处的平方距离。 */
    public record RayHit(Target target, double distanceSquared) {
    }

    private record Substitution(int crowEntityId, Vec3d crowPos, long time) {
    }

    private BlackRavenCrowTargets() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            SUBSTITUTIONS.clear();
            blastAttempts = null;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            SUBSTITUTIONS.clear();
            blastAttempts = null;
        });
    }

    // ---- Who may be hit / 谁可以被命中 ----

    /**
     * Server: {@code entity} as a crow {@code attacker} may hit, else null. The crow must be live (its owner's session
     * still flies it) and in the attacker's world; a player attacker must be alive in survival or adventure and never
     * the owner (the body cannot use items anyway); a null attacker is an ownerless blast.
     * 服务端：{@code entity} 是 {@code attacker} 可命中的乌鸦时返回目标，否则为 null。乌鸦须存活（主人会话仍在操控）且与攻击者
     * 同一世界；玩家攻击者须存活且非旁观/创造，且绝不是主人本人（本体本就不能使用物品）；null 攻击者表示无主爆炸。
     */
    public static @Nullable Target hittable(@Nullable Entity attacker, @Nullable Entity entity) {
        if (!(entity instanceof BlackRavenCrowEntity crow) || crow.getWorld().isClient() || crow.isRemoved()) {
            return null;
        }
        ServerPlayerEntity owner = BlackRavenCrowSessions.ownerOf(crow);
        if (owner == null || owner.getWorld() != crow.getWorld()) {
            return null;
        }
        if (attacker != null) {
            if (attacker.getWorld() != crow.getWorld() || attacker.getUuid().equals(owner.getUuid())
                    || attacker instanceof PlayerEntity player && !GameFunctions.isPlayerAliveAndSurvival(player)) {
                return null;
            }
        }
        return new Target(crow, owner);
    }

    /** Every live crow in {@code world} that {@code attacker} may hit. / {@code world} 中 {@code attacker} 可命中的所有存活乌鸦。 */
    public static List<Target> live(ServerWorld world, @Nullable Entity attacker) {
        List<Target> targets = new ArrayList<>();
        for (ServerPlayerEntity player : world.getPlayers()) {
            Target target = hittable(attacker, BlackRavenCrowSessions.crowOf(player));
            if (target != null) {
                targets.add(target);
            }
        }
        return targets;
    }

    /** {@link #live} without the crows whose owner {@link #mayAffect} refuses for {@code action}. / 去掉被拒乌鸦的 live。 */
    public static List<Target> live(ServerWorld world, @Nullable Entity attacker, @Nullable Identifier action) {
        List<Target> targets = live(world, attacker);
        targets.removeIf(target -> !mayAffect(attacker, target.owner(), action));
        return targets;
    }

    /**
     * Cheap pre-check for the per-shot entries: whether {@code attacker}'s world has any crow it may hit.
     * 每次射击入口的廉价预检：{@code attacker} 所在世界是否有其可命中的乌鸦。
     */
    public static boolean anyLive(ServerPlayerEntity attacker) {
        return attacker.getWorld() instanceof ServerWorld world && !live(world, attacker).isEmpty();
    }

    /**
     * Faction-core seam (deny wins): whether {@code attacker} may affect the crow's {@code owner} with
     * {@code action}, exactly as the faction core judges a hit on the owner's body ({@code PlayerAffectGuard}: no
     * player attacker, the owner itself or a null action always pass). Its own guards resolve only player
     * ids (Wathe's gun/knife receivers, projectile collisions, the {@code killPlayer} HEAD veto that would cancel the
     * kill after our session end), so every entry where a crow hit becomes an owner hit asks this first, and a refused
     * hit leaves the crow and its session alone.
     * 阵营核心接缝（拒绝优先）：{@code attacker} 能否以 {@code action} 影响乌鸦的主人 {@code owner}，判定与
     * 阵营核心对命中本体的判定完全一致（{@code PlayerAffectGuard}：非玩家攻击者、主人本人或 null 行为一律放行）。
     * 阵营核心自身的守卫只解析玩家 id（Wathe 枪/刀接收器、投射物碰撞，以及会在会话已结束后才取消击杀的
     * {@code killPlayer} HEAD 否决），因此每个把乌鸦命中变为主人命中的入口都先询问此处，被拒的命中不触碰乌鸦及其会话。
     */
    public static boolean mayAffect(@Nullable Entity attacker, @Nullable ServerPlayerEntity owner,
                                    @Nullable Identifier action) {
        if (!(attacker instanceof PlayerEntity player) || owner == null || action == null
                || player.getUuid().equals(owner.getUuid())) {
            return true;
        }
        return SparkFactionApi.canAffectPlayer(player, owner, action, GameWorldComponent.KEY.get(owner.getWorld()));
    }

    /**
     * Whether a non-forced kill of the crow's {@code owner} by {@code killer} for {@code deathReason} can land at all:
     * {@link #mayAffect}, and not voided by the Specter's Otherworld targeting rule
     * ({@code SpecterOtherworldService#blocksKill}, whose {@code killPlayer} HEAD veto would likewise cancel the kill
     * only after our session end). Every place that ends a session ahead of an owner kill asks this, so a kill that
     * cannot land leaves the crow and its session alone.
     * {@code killer} 以 {@code deathReason} 对乌鸦主人 {@code owner} 的非强制击杀是否可能生效：需通过 {@link #mayAffect}，且不会被
     * 幽魂里世界索敌规则作废（{@code SpecterOtherworldService#blocksKill}，其 {@code killPlayer} HEAD 否决同样只会在会话结束后
     * 才取消击杀）。所有在击杀主人之前结束会话的位置都先询问此处，因此无法生效的击杀不触碰乌鸦及其会话。
     */
    public static boolean killCanLand(@Nullable ServerPlayerEntity killer, @Nullable ServerPlayerEntity owner,
                                      @Nullable Identifier deathReason) {
        return mayAffect(killer, owner, deathReason)
                && (owner == null || !SpecterOtherworldService.blocksKill(owner, killer, deathReason, false));
    }

    /** {@link #hittable} plus {@link #mayAffect} for {@code action}. / {@link #hittable} 加上对 action 的许可判定。 */
    public static @Nullable Target hittable(@Nullable Entity attacker, @Nullable Entity entity,
                                            @Nullable Identifier action) {
        Target target = hittable(attacker, entity);
        return target != null && mayAffect(attacker, target.owner(), action) ? target : null;
    }

    // ---- Owner substitution / 主人替身 ----

    /**
     * Hands {@code target}'s owner to the weapon's own player path and arms the kill link for this tick (class doc).
     * 把 {@code target} 的主人交给武器自身的玩家路径，并为本刻装好击杀链接（见类说明）。
     */
    public static ServerPlayerEntity substitute(Target target) {
        BlackRavenCrowEntity crow = target.crow();
        SUBSTITUTIONS.put(target.owner().getUuid(),
                new Substitution(crow.getId(), crow.getPos(), crow.getWorld().getTime()));
        return target.owner();
    }

    /**
     * Drops a pending substitution of {@code entity}: a receiver that resolved a real player id (a direct body hit)
     * measures that player normally, even right after a crow hit on the same owner this tick.
     * 丢弃 {@code entity} 的待生效替身：接收器解析到真实玩家 id（直接命中本体）时按常规量取该玩家，即使本刻刚命中过同一主人的乌鸦。
     */
    public static void forget(@Nullable Entity entity) {
        if (entity instanceof ServerPlayerEntity player && !SUBSTITUTIONS.isEmpty()) {
            SUBSTITUTIONS.remove(player.getUuid());
        }
    }

    /** True while {@code entity} is an owner substituted this tick. / {@code entity} 是本刻被替身的主人时为真。 */
    public static boolean isSubstituted(@Nullable Entity entity) {
        return substitution(entity) != null;
    }

    /**
     * Where the substituted crow was when it was hit (for the weapon's own impact sound), else null.
     * 被替身的乌鸦被命中时所在位置（供武器自身的命中声使用）；否则为 null。
     */
    public static @Nullable Vec3d substitutedCrowPos(@Nullable Entity entity) {
        Substitution substitution = substitution(entity);
        return substitution == null ? null : substitution.crowPos();
    }

    /**
     * The kill link as an immunity that never voids, the same in both damage modes ({@code SparkDLC#registerProtections},
     * at the place of its classic hook, {@code BlackRavenCrowKillLinkMixin} at the HEAD of {@code killPlayer}, which asks
     * it through {@code ClassicProtection}). It reacts to the ATTACK, not to a death: a victim substituted for its crow
     * this tick loses its session before anything can stop the attack, so the owner is back in the body whether a later
     * immunity or a shield then stops it, and a victim struck inside an open blast scope is recorded whatever becomes
     * of the hit (2026-12-03, mode parity: on the body-health pool a hit that only wounds or is absorbed never reaches
     * {@code killPlayer}, so as a kill hook alone the link missed it there; a Wathe grenade's pool rays on a Raven Form
     * owner's body then left him to the crow pass as well). An attack an earlier immunity voided does not reach it, as
     * for the kill. Always {@code pass}.
     * 击杀链接作为一项从不判无效的免疫，两种伤害模式相同（{@code SparkDLC#registerProtections}，位于其原模式钩子的位置，即
     * {@code killPlayer} HEAD 处的 {@code BlackRavenCrowKillLinkMixin}，该钩子经 {@code ClassicProtection} 询问它）。它回应的是
     * <b>攻击</b>而非死亡：本刻被替身为乌鸦的受害者在任何东西能挡下攻击之前就结束会话，因此无论其后的免疫或护盾是否挡下攻击，主人都已
     * 回到本体；在打开的爆炸作用域中受击的受害者无论受击结果如何都会被记录（2026-12-03，模式互通：在部位血量池上，只造成伤势或被吸收
     * 的受击从不走到 {@code killPlayer}，因此仅作为击杀钩子时链接在那里漏掉了它；Wathe 手雷落在化鸦主人本体上的血量池射线随后还会让
     * 乌鸦扫描再处死他一次）。被更早的免疫判为无效的攻击到不了这里，与击杀相同。总是答复 {@code pass}。
     */
    public static ProtectionAnswer answer(Attack attack) {
        beforeKillPlayer(attack.victim(), attack.killer(), attack.deathReason());
        return ProtectionAnswer.pass();
    }

    /**
     * Kill link ({@link #answer}): a victim substituted this tick loses its session first ({@code CROW_KILLED}, no
     * Homing Feather), as {@code killOwnerVia} does, unless the attack cannot land ({@link #killCanLand}: the faction
     * core refuses {@code killer} on it for {@code deathReason}, or the Specter's Otherworld rule voids it): that attack
     * is voided by the refusing immunity, so the crow and its session stay. Also records the victim of an open blast
     * scope ({@link #recordBlastAttempts}).
     * 击杀链接（{@link #answer}）：本刻被替身的受害者先结束会话（{@code CROW_KILLED}，不使用归羽），与 {@code killOwnerVia} 一致；
     * 但该攻击无法生效时（{@link #killCanLand}：阵营核心以 {@code deathReason} 拒绝 {@code killer} 影响它，或被幽魂里世界规则作废），
     * 它会被相应的免疫判为无效，乌鸦与会话保持不变。同时记录打开的爆炸作用域中的受害者（{@link #recordBlastAttempts}）。
     */
    private static void beforeKillPlayer(@Nullable ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                         @Nullable Identifier deathReason) {
        if (victim == null) {
            return;
        }
        if (blastAttempts != null) {
            blastAttempts.add(victim.getUuid());
        }
        if (SUBSTITUTIONS.isEmpty()) {
            return;
        }
        Substitution substitution = substitution(victim);
        if (substitution == null) {
            return;
        }
        SUBSTITUTIONS.remove(victim.getUuid());
        BlackRavenCrowEntity crow = BlackRavenCrowSessions.crowOf(victim);
        if (crow != null && crow.getId() == substitution.crowEntityId() && killCanLand(killer, victim, deathReason)) {
            BlackRavenCrowSessions.end(victim, BlackRavenCrowEndReason.CROW_KILLED);
        }
    }

    /**
     * Runs {@code blast} (a weapon's own kill loop) and returns the UUID of every victim it attacked, in either damage
     * mode, through the kill link, so a crow pass after it never hits a Black Raven twice for one blast. Server thread;
     * not reentrant (an inner scope only adds to the outer one); the end-of-tick sweep closes a scope an exception left
     * open.
     * 执行 {@code blast}（武器自身的击杀循环），并经击杀链接返回其在任一伤害模式下攻击过的每个受害者的 UUID，使其后的乌鸦扫描
     * 不会因同一次爆炸两次命中同一黑羽鸦。服务端线程；不可重入（内层作用域只并入外层）；异常遗留的作用域由刻末清扫关闭。
     */
    public static Set<UUID> recordBlastAttempts(Runnable blast) {
        if (blastAttempts != null) {
            Set<UUID> outer = blastAttempts;
            blast.run();
            return Set.copyOf(outer);
        }
        blastAttempts = new HashSet<>();
        try {
            blast.run();
            return Set.copyOf(blastAttempts);
        } finally {
            blastAttempts = null;
        }
    }

    private static @Nullable Substitution substitution(@Nullable Entity entity) {
        if (!(entity instanceof ServerPlayerEntity player) || SUBSTITUTIONS.isEmpty()) {
            return null;
        }
        Substitution substitution = SUBSTITUTIONS.get(player.getUuid());
        return substitution != null && substitution.time() == player.getWorld().getTime() ? substitution : null;
    }

    // ---- Ray queries / 射线查询 ----

    /**
     * The nearest crow {@code shooter} may hit whose lag-compensated volumes (grown by {@code growth}) the segment
     * {@code start -> end} enters strictly nearer than {@code beatSquared}; null otherwise. The caller clips the
     * segment to blocks, so a crow behind a wall is never hit.
     * {@code shooter} 可命中、且线段 {@code start -> end} 严格早于 {@code beatSquared} 进入其延迟补偿体积（按 {@code growth}
     * 扩大）的最近乌鸦；否则为 null。调用方负责按方块截断线段，因此墙后的乌鸦永远打不到。
     */
    public static @Nullable RayHit nearestOnRay(ServerPlayerEntity shooter, Vec3d start, Vec3d end, double growth,
                                                double beatSquared) {
        if (!(shooter.getWorld() instanceof ServerWorld world)) {
            return null;
        }
        RayHit best = null;
        double closest = beatSquared;
        for (Target target : live(world, shooter)) {
            double entry = BlackRavenCrowHitRules.entrySquared(start, end,
                    BlackRavenCrowHitboxHistory.hitVolumes(shooter, target.crow(), growth));
            if (BlackRavenCrowHitRules.crowWins(entry, closest)) {
                closest = entry;
                best = new RayHit(target, entry);
            }
        }
        return best;
    }

    /**
     * Squared entry of the segment into {@code target}'s lag-compensated volumes (grown by {@code growth}); -1 on a
     * miss. / 线段进入 {@code target} 延迟补偿体积（按 {@code growth} 扩大）处的平方距离；未命中为 -1。
     */
    public static double entrySquared(ServerPlayerEntity shooter, Target target, Vec3d start, Vec3d end,
                                      double growth) {
        return BlackRavenCrowHitRules.entrySquared(start, end,
                BlackRavenCrowHitboxHistory.hitVolumes(shooter, target.crow(), growth));
    }

    /**
     * Server melee re-check for a client-picked crow: the nearest of its lag-compensated volumes within {@code reach}
     * of the attacker's eye, and a clear COLLIDER line from the eye to the crow's current box or to a point of the
     * nearest volume. / 客户端选中乌鸦时的服务端近战复查：其延迟补偿体积中离攻击者眼睛最近者在 {@code reach} 内，且眼睛到乌鸦
     * 当前箱体或最近体积某点的 COLLIDER 视线畅通。
     */
    public static boolean inMeleeReach(ServerPlayerEntity attacker, Target target, double reach) {
        Vec3d eye = attacker.getEyePos();
        Box nearest = null;
        double closest = Double.POSITIVE_INFINITY;
        for (Box volume : BlackRavenCrowHitboxHistory.hitVolumes(attacker, target.crow(), 0.0)) {
            double distance = volume.squaredMagnitude(eye);
            if (distance < closest) {
                closest = distance;
                nearest = volume;
            }
        }
        if (nearest == null || !BlackRavenCrowHitRules.withinReach(closest, reach)) {
            return false;
        }
        return visibleFrom(attacker.getWorld(), eye, List.of(target.crow().getBoundingBox(), nearest), attacker);
    }

    /**
     * Server confirm for a client-picked hitscan shot on a crow (revolver, derringer, API-routed guns): the crow within
     * {@code maxDistance}, and the shooter's look ray (clipped at the first block) entering its lag-compensated volumes
     * grown by {@link BlackRavenCrowHitRules#GUN_CONFIRM_GROWTH}.
     * 客户端选中乌鸦时的服务端即时射击确认（左轮、德林加、经 API 转入的枪械）：乌鸦在 {@code maxDistance} 内，且射手视线射线（在第一个
     * 方块处截断）进入其按 {@link BlackRavenCrowHitRules#GUN_CONFIRM_GROWTH} 扩大的延迟补偿体积。
     */
    public static boolean gunAimed(ServerPlayerEntity shooter, Target target, double maxDistance) {
        if (!(maxDistance > 0.0) || shooter.distanceTo(target.crow()) >= maxDistance) {
            return false;
        }
        Vec3d eye = shooter.getEyePos();
        Vec3d end = clipToBlocks(shooter.getWorld(), eye,
                eye.add(shooter.getRotationVec(1.0F).multiply(maxDistance)), shooter);
        return entrySquared(shooter, target, eye, end, BlackRavenCrowHitRules.GUN_CONFIRM_GROWTH) >= 0.0;
    }

    // ---- Competitors / 竞争对象 ----

    /**
     * Squared entry of the segment into the nearest live Magician puppet {@code attacker} may end (box grown by
     * {@code growth}, the puppet hooks' own measure); +inf when none.
     * 线段进入 {@code attacker} 可结束的最近存活魔术师皮套（箱体按 {@code growth} 扩大，即皮套钩子自身的量法）处的平方距离；
     * 没有时为正无穷。
     */
    public static double puppetSquared(ServerPlayerEntity attacker, Vec3d start, Vec3d end, double growth) {
        if (!(attacker.getWorld() instanceof ServerWorld world)) {
            return Double.POSITIVE_INFINITY;
        }
        double nearest = Double.POSITIVE_INFINITY;
        for (MagicianPlaybackEntity puppet : MagicianPlaybackManager.livePuppets(world)) {
            if (!MagicianPuppetHits.isHittablePuppet(attacker, puppet)) {
                continue;
            }
            double entry = BlackRavenCrowHitRules.entrySquared(start, end,
                    List.of(puppet.getBoundingBox().expand(Math.max(0.0, growth))));
            if (entry >= 0.0 && entry < nearest) {
                nearest = entry;
            }
        }
        return nearest;
    }

    /**
     * The device competitor of the crow step: the squared entry of the segment into the nearest live Seeker device
     * {@code attacker} may break ({@link #breakableDeviceSquared}), lowered to the nearest live Bomber drone on the
     * block-clipped segment when that drone is strictly nearer (read-only, {@code DroneWeaponHits.nearestDroneSquared});
     * +inf when neither is there. Nearest wins between drones and the crow: the crow step runs before the Seeker device
     * step and skips that step when the crow is strictly nearer than every competitor it measures here (the Hunter
     * shotgun, the Feather Blade, the shuriken / skull / potion shell tick sweeps and the throwing axe pierce cut), and
     * a drone absorbs only inside that device step, so without this a drone never got the chance to beat a farther crow.
     * With it the crow loses to a nearer drone and the device step then breaks the drone as before. The USEC rifle and
     * the backblast already let a drone win (their crow step shrinks the reach the device step uses), so they do not
     * ask this.
     * 乌鸦步骤的设备竞争对象：线段进入 {@code attacker} 可打坏的最近存活搜寻者设备处的平方距离（{@link #breakableDeviceSquared}），
     * 当按方块截断的线段上最近的存活炸弹客无人机严格更近时压低到该无人机（只读，{@code DroneWeaponHits.nearestDroneSquared}）；
     * 两者都没有时为正无穷。无人机与乌鸦之间最近者命中：乌鸦步骤在搜寻者设备步骤之前执行，乌鸦严格近于此处量取的所有竞争对象
     * （猎人猎枪、羽刃、手里剑 / 凋灵之首 / 药炮弹的逐刻扫掠、飞斧贯穿截断）时跳过设备步骤，而无人机只在该设备步骤内吸收，
     * 因此若没有这一步，无人机从来没有机会胜过更远的乌鸦。有了它，乌鸦输给更近的无人机，随后设备步骤照旧将其击毁。USEC 步枪与
     * 尾焰已能让无人机胜出（其乌鸦步骤缩短了设备步骤使用的距离），因此不询问这里。
     */
    public static double deviceSquared(ServerPlayerEntity attacker, Vec3d start, Vec3d end) {
        double device = breakableDeviceSquared(attacker, start, end);
        return BlackRavenCrowHitRules.nearerCompetitor(device, DroneWeaponHits.nearestDroneSquared(attacker, start, end));
    }

    /**
     * Squared entry of the segment into the nearest live Seeker device {@code attacker} may break (margin-grown box,
     * the device hooks' own measure); +inf when none. A device the attacker may not break is transparent, as in the
     * device hooks.
     * 线段进入 {@code attacker} 可打坏的最近存活搜寻者设备（按瞄准余量扩大，即设备钩子自身的量法）处的平方距离；没有时为
     * 正无穷。攻击者不能打坏的设备是透明的，与设备钩子一致。
     */
    private static double breakableDeviceSquared(ServerPlayerEntity attacker, Vec3d start, Vec3d end) {
        World world = attacker.getWorld();
        List<SeekerDeviceEntity> devices = world.getEntitiesByClass(SeekerDeviceEntity.class,
                new Box(start, end).expand(SEARCH_PADDING), device -> device.isAlive() && !device.isRemoved());
        if (devices.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        double nearest = Double.POSITIVE_INFINITY;
        for (SeekerDeviceEntity device : devices) {
            double entry = BlackRavenCrowHitRules.entrySquared(start, end,
                    List.of(device.getBoundingBox().expand(Math.max(0.0, device.targetingMargin()))));
            if (entry >= 0.0 && entry < nearest && !SeekerDeviceRaycast.isOwnDevice(attacker, device)
                    && SeekerDamageRules.mayBreak(attacker, SeekerDeviceService.findOwner(device), game)) {
                nearest = entry;
            }
        }
        return nearest;
    }

    // ---- Geometry helpers / 几何辅助 ----

    /** {@code end} cut at the first COLLIDER block. / 在第一个 COLLIDER 方块处截断的终点。 */
    public static Vec3d clipToBlocks(World world, Vec3d start, Vec3d end, Entity context) {
        HitResult block = world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, context));
        return block.getType() == HitResult.Type.MISS ? end : block.getPos();
    }

    /**
     * True when a COLLIDER line from {@code from} reaches some sample point of any volume (the Seeker sample set: centre,
     * face centres and corners, each inset). / 从 {@code from} 出发的 COLLIDER 线段能到达任一体积的某个采样点时为真。
     */
    public static boolean visibleFrom(World world, Vec3d from, List<Box> volumes, @Nullable Entity context) {
        for (Box volume : volumes) {
            if (SeekerDamageRules.hasLineOfSight(world, from, volume, context)) {
                return true;
            }
        }
        return false;
    }
}
