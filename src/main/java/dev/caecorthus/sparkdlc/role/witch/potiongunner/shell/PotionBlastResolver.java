package dev.caecorthus.sparkdlc.role.witch.potiongunner.shell;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.item.grenade.BlastBodyRays;
import dev.caecorthus.sparkdlc.item.grenade.BlastRayGeometry;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionShellType;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Server-only blast targeting, grenade rules plus cover. A candidate is a living round participant in
 * survival/adventure whose body overlaps the N×N×N cube ({@link PotionBlastRings#inCube}) and whose feet, body centre
 * or eye the blast reaches ({@link PotionBlastCover}: the grenades' hardness rays, so furniture only shortens the
 * blast while the train's walls and closed doors stop it). Factions use the target's real effective
 * faction ({@code SparkFactionApi.resolveEffectiveFaction}), never the Black Raven {@code isRole} overlay; an unknown
 * faction counts as an ally (fail closed). GW-DK/AC/MR drop allies and the gunner; TR keeps everyone and flags them.
 * Every non-self target also needs the online gunner's affect permission ({@link PotionGunnerRules#BLAST_ACTION}:
 * Wraith isolation) and Vendetta exact-pair isolation; an offline gunner vetoes nobody, the faction filter still
 * applies. Health mode changes one thing, for TR alone: a candidate the body-health pool covers is caught when one of
 * the blast's rays strikes a part of the body, and the hit carries those rays ({@link #bodyRays}).
 * 仅服务端的爆炸目标判定：手雷规则加遮挡。候选者为生存/冒险模式、存活的对局参与者，其身体与 N×N×N 立方体重叠，且爆炸能
 * 到达其脚部、身体中心或眼睛（{@link PotionBlastCover}：手雷的硬度射线，家具只缩短爆炸范围，列车的墙与关闭的门照样
 * 挡住）。阵营取目标真实的有效阵营
 * （{@code SparkFactionApi.resolveEffectiveFaction}），绝不使用黑羽鸦 {@code isRole} 伪装覆盖；阵营未知按己方处理（失败
 * 关闭）。GW-DK/AC/MR 排除己方与药炮手本人；TR 保留所有人并加以标记。每个非本人目标还须通过在线药炮手的影响许可（冤魂隔
 * 离）与复仇者精确配对隔离；药炮手离线时不做该否决，但阵营过滤照常。血量模式只改动一处，且仅限 TR：部位血量池覆盖的
 * 候选者在爆炸的某条射线击中其身体部位时被波及，命中记录带有这些射线（{@link #bodyRays}）。
 */
public final class PotionBlastResolver {
    private PotionBlastResolver() {
    }

    /** Targets caught by one blast, in world player order. / 一次爆炸波及的目标，按世界玩家顺序。 */
    public static List<PotionBlastHit> resolve(ServerWorld world, Vec3d center, PotionShellType type,
                                               @Nullable UUID gunnerUuid, @Nullable ServerPlayerEntity gunner) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        int size = type.size();
        PotionBlastCover cover = PotionBlastCover.of(world, center, type);
        BlastBodyRays bodyRays = bodyRays(world, center, type, gunnerUuid, gunner, game);
        List<PotionBlastHit> hits = new ArrayList<>();
        for (ServerPlayerEntity target : world.getPlayers()) {
            if (!isCandidate(target)) {
                continue;
            }
            double dx = target.getX() - center.x;
            double dz = target.getZ() - center.z;
            // A body of this blast is caught by its rays, never by the cube rule, and was already kept when the
            // bodies were chosen. / 本次爆炸的身体只由射线判定，不走立方体规则，并且在挑选身体时已通过保留判定。
            boolean body = bodyRays.covers(target);
            int[] struck = bodyRays.on(target);
            if (body ? struck == null : !cover.catches(target)) {
                continue;
            }
            boolean self = isSelf(gunnerUuid, target.getUuid());
            boolean ally = isAlly(SparkFactionApi.resolveEffectiveFaction(target, game));
            if (!body && !keeps(type.hitsEveryone(), self, ally, gunner != null,
                    () -> gunnerMayAffect(gunner, target, game))) {
                continue;
            }
            int ring = PotionBlastRings.ring(size, dx, dz);
            hits.add(new PotionBlastHit(target, ring, PotionBlastRings.factor(size, ring), ally, self, struck, null));
        }
        if (type == PotionShellType.TR) {
            addCrows(world, center, size, cover, gunnerUuid, gunner, game, hits);
        }
        return List.copyOf(hits);
    }

    /**
     * The rays of a TR blast on the bodies the body-health pool covers (health mode; {@code BlastRayGeometry}): the
     * lethal shell does not ask whether such a player is caught, it casts the grenades' rays at the body-part boxes
     * and damages what each ray strikes first. The bodies are the players this blast could hit at all, the pool
     * covering them: candidates the gunner's rules let it affect ({@link #keeps}); they alone stop and receive
     * rays. The cube is kept as the measure ({@code Metric.CUBE}): the reach is half the edge and a point has used
     * up its largest offset from the centre on one axis, which is {@link PotionBlastRings#cubeDistance} of a point
     * and the measure {@link PotionBlastCover} gives a box, so in open air a ray ends where it leaves the 9×9×9
     * cube, and blocks cost what they cost the cover. No shape context, as for the cover. The three other shells
     * deal no damage and never cast rays; neither does a TR blast with no such body, which then resolves exactly as
     * before.
     * TR 爆炸投向部位血量池所覆盖身体的射线（血量模式；{@code BlastRayGeometry}）：这种致命炮弹不再询问此类玩家是否被波及，
     * 而是向部位箱体投出手雷的射线，对每条射线最先击中的部位造成伤害。身体即本次爆炸原本就可能命中、且由血量池覆盖的玩家：
     * 药炮手的规则允许其影响的候选者（{@link #keeps}）；只有他们会挡住并承受射线。量法仍是立方体（{@code Metric.CUBE}）：
     * 射程为边长的一半，一个点已用去的射程是它相对爆心在单轴上的最大偏移，也就是 {@link PotionBlastRings#cubeDistance}
     * 对一个点的取值、以及 {@link PotionBlastCover} 对碰撞箱的量法，因此空旷处射线在离开 9×9×9 立方体的位置终止，方块的消耗
     * 与遮挡判定中相同。与遮挡判定一样不带形状上下文。其余三种炮弹不造成伤害，从不投射线；没有此类身体的 TR 爆炸也不投，
     * 其判定与以往完全相同。
     */
    private static BlastBodyRays bodyRays(ServerWorld world, Vec3d center, PotionShellType type,
                                          @Nullable UUID gunnerUuid, @Nullable ServerPlayerEntity gunner,
                                          GameWorldComponent game) {
        if (type != PotionShellType.TR) {
            return BlastBodyRays.NONE;
        }
        List<ServerPlayerEntity> bodies = new ArrayList<>();
        for (ServerPlayerEntity target : world.getPlayers()) {
            if (isCandidate(target) && BodyDamageService.applies(target)
                    && keeps(true, isSelf(gunnerUuid, target.getUuid()),
                    isAlly(SparkFactionApi.resolveEffectiveFaction(target, game)), gunner != null,
                    () -> gunnerMayAffect(gunner, target, game))) {
                bodies.add(target);
            }
        }
        return bodies.isEmpty() ? BlastBodyRays.NONE : GrenadeBlastService.bodyRays(world, center,
                PotionBlastRings.half(type.size()), BlastRayGeometry.Metric.CUBE, null, bodies);
    }

    /**
     * Raven Form seam (plan v2 §2.5): only the lethal TR shell catches a crow. The player rule is measured at the crow
     * (its box overlapping the cube, the blast reaching its feet, centre or eye) and judged on its owner (liveness,
     * faction flags, the gunner's permission); the hit carries the substituted owner, so TR's own kill, ally flag and
     * reward apply to the Black Raven as if it stood there. The gunner's own crow and an owner whose body is already
     * caught are skipped. / 化鸦接缝（计划 v2 §2.5）：只有致命的 TR 炮弹会波及乌鸦。玩家规则在乌鸦处量取（其箱体与立方体重叠，
     * 爆炸能到达其脚部、中心或眼睛），并以其主人判定（存活、阵营标记、药炮手许可）；命中记录的是被替身的主人，因此 TR 自身的击杀、
     * 己方标记与奖励如同黑羽鸦站在该处一样生效。跳过药炮手自己的乌鸦，以及本体已被波及的主人。
     *
     * <p>Health mode: an owner whose body was only struck by rays ({@code bodyRays} set) is not thereby killed, so its
     * caught crow is not skipped but attached to that body hit ({@link PotionBlastHit#withCrow}); TR then kills the
     * owner through the crow after the body damage, and the hit still counts once.
     * 血量模式：本体只是被射线击中的主人（已设置 {@code bodyRays}）并不因此被击杀，所以其被波及的乌鸦不会被跳过，而是挂到那次
     * 身体命中上（{@link PotionBlastHit#withCrow}）；TR 随后在部位伤害之后经由乌鸦击杀主人，这次命中仍只计一次。</p>
     */
    private static void addCrows(ServerWorld world, Vec3d center, int size, PotionBlastCover cover,
                                 @Nullable UUID gunnerUuid, @Nullable ServerPlayerEntity gunner, GameWorldComponent game,
                                 List<PotionBlastHit> hits) {
        for (BlackRavenCrowTargets.Target crow : BlackRavenCrowTargets.live(world, null)) {
            ServerPlayerEntity owner = crow.owner();
            int body = bodyHitOf(hits, owner);
            if (!isCandidate(owner) || isSelf(gunnerUuid, owner.getUuid())
                    || body >= 0 && (hits.get(body).bodyRays() == null || hits.get(body).crow() != null)) {
                continue;
            }
            Entity entity = crow.crow();
            double dx = entity.getX() - center.x;
            double dz = entity.getZ() - center.z;
            if (!cover.catches(entity)) {
                continue;
            }
            boolean ally = isAlly(SparkFactionApi.resolveEffectiveFaction(owner, game));
            if (!keeps(true, false, ally, gunner != null, () -> gunnerMayAffect(gunner, owner, game))) {
                continue;
            }
            if (body >= 0) {
                hits.set(body, hits.get(body).withCrow(crow));
                continue;
            }
            int ring = PotionBlastRings.ring(size, dx, dz);
            hits.add(new PotionBlastHit(BlackRavenCrowTargets.substitute(crow), ring,
                    PotionBlastRings.factor(size, ring), ally, false));
        }
    }

    /** The index of the hit on {@code owner}'s own body, or -1. / {@code owner} 本体那次命中的下标，没有则为 -1。 */
    private static int bodyHitOf(List<PotionBlastHit> hits, ServerPlayerEntity owner) {
        for (int index = 0; index < hits.size(); index++) {
            if (hits.get(index).target() == owner) {
                return index;
            }
        }
        return -1;
    }

    /**
     * Pure verdict for a candidate already inside the cube and reached by the blast. The gunner is kept only by TR;
     * allies only by TR; any other target needs the online gunner's permission (an offline gunner vetoes nobody).
     * 已在立方体内且被爆炸波及的候选者的纯判定：药炮手本人只被 TR 保留；己方只被 TR 保留；其余目标需在线药炮手许可
     * （离线时不否决）。
     */
    static boolean keeps(boolean hitsEveryone, boolean self, boolean ally, boolean gunnerOnline,
                         BooleanSupplier gunnerMayAffect) {
        if (self) {
            return hitsEveryone;
        }
        if (ally && !hitsEveryone) {
            return false;
        }
        return !gunnerOnline || gunnerMayAffect.getAsBoolean();
    }

    /** Witch faction, or unknown (fail closed). / 魔女阵营或阵营未知（失败关闭）。 */
    static boolean isAlly(@Nullable Identifier effectiveFaction) {
        return effectiveFaction == null || SparkDlcFactions.WITCH.equals(effectiveFaction);
    }

    static boolean isSelf(@Nullable UUID gunnerUuid, UUID target) {
        return gunnerUuid != null && gunnerUuid.equals(target);
    }

    /** Mirrors the Vendetta packet guard: an active endpoint is reachable only by its exact pair. / 复仇者隔离。 */
    static boolean vendettaAllows(boolean gunnerVendetta, boolean targetVendetta, boolean exactPair) {
        return !(gunnerVendetta || targetVendetta) || exactPair;
    }

    /**
     * Living, playing, survival/adventure; Wathe-dead or role-less players are never caught. A Last Escape (trait)
     * player is untouchable, as for the Shock Device and the Time Stealer.
     * 存活参与者；Wathe 判定死亡或无职业的玩家永不被波及。处于最后逃脱词条的玩家不可被影响，与电击装置、窃时者一致。
     */
    private static boolean isCandidate(PlayerEntity player) {
        return GameFunctions.isPlayerAliveAndSurvival(player) && GameFunctions.isPlayerPlayingAndAlive(player)
                && !SparkTraitsApi.isLastEscapeActive(player);
    }

    /** Any part of {@code box} is in the cube around {@code center}. / {@code box} 任一部分位于爆心周围的立方体内。 */
    public static boolean inCube(int size, Box box, Vec3d center) {
        return PotionBlastRings.inCube(size, box.minX - center.x, box.maxX - center.x, box.minZ - center.z,
                box.maxZ - center.z, box.minY - center.y, box.maxY - center.y);
    }

    private static boolean gunnerMayAffect(@Nullable ServerPlayerEntity gunner, ServerPlayerEntity target,
                                           GameWorldComponent game) {
        return gunner != null
                && SparkFactionApi.canAffectPlayer(gunner, target, PotionGunnerRules.BLAST_ACTION, game)
                && vendettaAllows(VendettaInteractionService.isActiveVendetta(gunner),
                VendettaInteractionService.isActiveVendetta(target),
                VendettaInteractionService.isExactPair(gunner, target));
    }
}
