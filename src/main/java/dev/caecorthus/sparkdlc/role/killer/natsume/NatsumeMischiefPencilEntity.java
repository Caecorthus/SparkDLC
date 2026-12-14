package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerDeviceKind;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDamageRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastGeometry;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/**
 * 夏目安安's placed Mischief pencil ({@code sparkdlc:mischief_pencil}, 捣蛋鬼, owner 2026-12-04). It sticks out of the
 * block face it was placed on, its graphite tip pointing straight out along the face normal ({@link #facing()}, synced
 * through the DataTracker because it is pure appearance). The placer UUID is synced too ({@link #guestPlacerUuid()}),
 * only so the placer's own client never aims her weapons at her own pencil (Wathe already syncs every role to every
 * client, so it reveals nothing new). It attacks ONCE: on the first tick of an ACTIVE round (never once the round is
 * decided and STOPPING) a valid target exists it stabs the nearest one and vanishes ({@link #findTarget},
 * {@link #strike}).
 *
 * <p>Target: any living round participant ({@link RoundParticipants#MINI_WITHER_TARGET}) who is not a 夏目安安, of any
 * faction, whose body centre is within {@link NatsumeShopRules#MISCHIEF_RANGE} of the tip and one of whose sight points
 * (body centre, eye, feet, the Mini Wither's order) is inside the 90° cone around the tip direction with a clear
 * COLLIDER line from the tip. While the placer is playing and alive the faction core's veto
 * ({@code SparkFactionApi.canAffectPlayer(placer, target, sparkdlc:mischief_pencil)}) and the single-target selection
 * veto ({@code DirectSkillTargeting.allows}) apply and the hit is credited to her; once she is dead or out of the round
 * the pencil still strikes, crediting nobody.</p>
 *
 * <p>Hit, both modes: Slowness II for 2 s and a small knockback away from the pencil. Where the hit lands on the
 * body-health pool ({@code Attacks.landsOnPool}) it is one attack through {@code Attacks.strike}: exactly
 * {@link NatsumeShopRules#MISCHIEF_PART_DAMAGE} points, no armour, on the part the tip-to-target line enters (the
 * vanilla hurt shown by the hit), the kill ({@link SparkDlcDeathReasons#MISCHIEF_PENCIL}, credited to the placer
 * while she is playing and alive) only if the pool turns lethal; a hit that wounds the body (not one the victim's
 * ward, {@code health.ward}, took whole) also gives 5 s of Pain
 * ({@code BodyConditions.causePain}) and at least minor bleeding on that part ({@code BodyConditions.ensureBleeding}).
 * In classic mode the pencil never kills: only the vanilla hurt (red flash and hurt sound) is shown.</p>
 *
 * <p>Breaking: a guest Seeker device ({@link SeekerDeviceEntity}, class comment there): every weapon that breaks the
 * Seeker's remote car breaks it the same way and with the same gate (the placer as proxy target, so the placer cannot
 * break their own pencil, on her own client too: {@code SeekerDeviceRaycast.isOwnDevice} reads
 * {@link #guestPlacerUuid()}). Round end: it is bound to the match it was placed in and removes itself when the round
 * stops running, that match is over or its placer goes offline (owner decision 2026-12-04: an offline placer's pencil
 * would otherwise stay armed and unbreakable); the Seeker's round sweep and {@link NatsumeMischiefService}'s reset
 * sweep also take it. Never saved.</p>
 *
 * 夏目安安放置的捣蛋鬼（{@code sparkdlc:mischief_pencil}，所有者 2026-12-04）。它插在被放置的方块表面上，石墨笔尖沿该面
 * 法线笔直朝外（{@link #facing()}，纯外观，因此经 DataTracker 同步）。放置者 UUID 也会同步（{@link #guestPlacerUuid()}），
 * 仅用于让放置者自己的客户端不把武器瞄向自己的铅笔（Wathe 本就把所有职业同步给每个客户端，因此不会泄露新信息）。它只攻击
 * <b>一次</b>：在 ACTIVE 对局中（对局已分胜负进入 STOPPING 后绝不出手）第一个存在有效目标的刻刺向最近的目标，然后消失
 * （{@link #findTarget}、{@link #strike}）。
 *
 * <p>目标：任何存活的对局参与者（{@link RoundParticipants#MINI_WITHER_TARGET}），不是夏目安安，阵营不限；其身体中心距笔尖
 * 不超过 {@link NatsumeShopRules#MISCHIEF_RANGE}，且其某个视线采样点（身体中心、眼睛、脚下，与小凋灵顺序相同）位于以笔尖方向
 * 为轴的 90° 锥形内，并从笔尖有无遮挡的 COLLIDER 视线。放置者在局且存活时，阵营核心的否决
 * （{@code SparkFactionApi.canAffectPlayer(placer, target, sparkdlc:mischief_pencil)}）与单体选择否决
 * （{@code DirectSkillTargeting.allows}）生效，命中记在她名下；她死亡或离开对局后铅笔照样出手，但不记在任何人名下。</p>
 *
 * <p>命中（两种模式）：缓慢 II 2 秒，以及远离铅笔的轻微击退。若这一击落在部位血量池上（{@code Attacks.landsOnPool}），它是
 * 经 {@code Attacks.strike} 的一次攻击：对笔尖到目标的连线进入的部位恰好造成 {@link NatsumeShopRules#MISCHIEF_PART_DAMAGE}
 * 点伤害，不计护甲（由该受击表现原版受击），只有血量池因此致死才执行击杀（{@link SparkDlcDeathReasons#MISCHIEF_PENCIL}，放置者
 * 在局且存活时记在其名下）；伤到身体的受击（而非被受害者的灵障 {@code health.ward} 整个承受的受击）还会带来 5 秒疼痛（{@code BodyConditions.causePain}），并在该部位至少造成小流血
 * （{@code BodyConditions.ensureBleeding}）。原模式下铅笔从不击杀：只表现原版受击（红闪与受击音）。</p>
 *
 * <p>损坏：它是搜寻者设备的访客设备（{@link SeekerDeviceEntity}，见其类注释）：能打坏搜寻者遥控小车的每种武器都以同样的方式、
 * 同样的门槛打坏它（以放置者为代理目标，因此放置者打不坏自己的铅笔，在她自己的客户端上也一样：
 * {@code SeekerDeviceRaycast.isOwnDevice} 读取 {@link #guestPlacerUuid()}）。回合结束：它绑定放置时的对局，在对局不再进行、
 * 该对局结束或放置者离线时自行移除（所有者 2026-12-04 决定：否则离线放置者的铅笔会一直待命且无法打坏）；搜寻者的回合清扫与
 * {@link NatsumeMischiefService} 的重置清扫也会带走它。从不存盘。</p>
 */
public final class NatsumeMischiefPencilEntity extends SeekerDeviceEntity {
    /** Box edge: the pencil sticks this far out of its face. / 箱体边长：铅笔伸出依附面的长度。 */
    public static final float SIZE = 0.4F;
    /** Ray weapons' aiming margin around the small box. / 射线武器在小箱体外的瞄准余量。 */
    static final double TARGET_MARGIN = 0.1D;

    private static final TrackedData<Direction> FACING =
            DataTracker.registerData(NatsumeMischiefPencilEntity.class, TrackedDataHandlerRegistry.FACING);
    private static final TrackedData<Optional<UUID>> PLACER =
            DataTracker.registerData(NatsumeMischiefPencilEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

    public NatsumeMischiefPencilEntity(EntityType<? extends NatsumeMischiefPencilEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(FACING, Direction.UP);
        builder.add(PLACER, Optional.empty());
    }

    /** The face normal its tip points along (client-visible). / 笔尖所指的依附面法线（客户端可见）。 */
    public Direction facing() {
        return dataTracker.get(FACING);
    }

    /** Server only; called once at placement. / 仅服务端；放置时调用一次。 */
    void setFacing(Direction facing) {
        dataTracker.set(FACING, facing);
    }

    /**
     * Pure rule: the feet position for a pencil placed at {@code hit} on face {@code side}: the box sits outside the
     * clicked block, against the face, its centre {@link #SIZE}/2 out along the normal.
     * 纯规则：在 {@code side} 面的 {@code hit} 处放置时铅笔的脚底位置：箱体位于被点击方块之外、贴着该面，中心沿法线伸出
     * {@link #SIZE}/2。
     */
    static Vec3d placement(Vec3d hit, Direction side) {
        double half = SIZE / 2.0D;
        Vec3d centre = hit.add(side.getOffsetX() * half, side.getOffsetY() * half, side.getOffsetZ() * half);
        return centre.subtract(0.0D, half, 0.0D);
    }

    /** The tip direction as a unit vector. / 笔尖方向的单位向量。 */
    public Vec3d axis() {
        Direction facing = facing();
        return new Vec3d(facing.getOffsetX(), facing.getOffsetY(), facing.getOffsetZ());
    }

    /** The tip: the far end of the box along the normal. / 笔尖：箱体沿法线的远端。 */
    public Vec3d tip() {
        double half = SIZE / 2.0D;
        return getPos().add(0.0D, half, 0.0D).add(axis().multiply(half));
    }

    // ---- Guest Seeker device / 搜寻者访客设备 ----

    @Override
    public boolean isGuestDevice() {
        return true;
    }

    /**
     * Never read for bookkeeping (a guest skips it); the camera is the Seeker device it resembles, small and stuck on
     * a face. / 从不用于记账（访客设备会跳过）；摄像头是它最像的搜寻者设备：小巧且贴在表面上。
     */
    /** Also syncs the placer to clients. / 同时把放置者同步给客户端。 */
    @Override
    public void setOwner(UUID ownerUuid, @Nullable String matchId) {
        super.setOwner(ownerUuid, matchId);
        dataTracker.set(PLACER, Optional.ofNullable(ownerUuid));
    }

    /** The synced placer, on both sides. / 同步的放置者，两端可用。 */
    @Override
    public @Nullable UUID guestPlacerUuid() {
        return dataTracker.get(PLACER).orElse(null);
    }

    @Override
    public SeekerDeviceKind kind() {
        return SeekerDeviceKind.CAMERA;
    }

    @Override
    public double targetingMargin() {
        return TARGET_MARGIN;
    }

    /**
     * Its own self-check in place of the Seeker's: a placer of record who is online, the round running (ACTIVE or
     * STOPPING), and still the match it was placed in (none outside a recorded match).
     * 以自身的自检取代搜寻者的：有记录且在线的放置者、对局进行中（ACTIVE 或 STOPPING），且仍是放置时的对局（放置于未记录的
     * 对局之外时无绑定）。
     */
    @Override
    protected boolean passesServerSelfCheck(ServerWorld world) {
        UUID owner = ownerUuid();
        if (owner == null || !GameWorldComponent.KEY.get(world).isRunning()
                || world.getServer().getPlayerManager().getPlayer(owner) == null) {
            return false;
        }
        String bound = matchId();
        return bound == null || bound.equals(SeekerTargeting.currentMatchId(world));
    }

    /** Snaps with a wooden crack and a spray of its own item. / 伴随木头断裂声与自身物品碎屑折断。 */
    @Override
    public void breakAsGuest(SeekerBreakSource source, @Nullable ServerPlayerEntity breaker) {
        if (getWorld() instanceof ServerWorld world) {
            Vec3d centre = getBoundingBox().getCenter();
            world.playSound(null, centre.x, centre.y, centre.z, SoundEvents.ENTITY_ITEM_BREAK, SoundCategory.BLOCKS,
                    0.8F, 1.2F);
            world.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM,
                            new ItemStack(SparkDlcItems.mischiefPencil())),
                    centre.x, centre.y, centre.z, 8, 0.1D, 0.1D, 0.1D, 0.05D);
        }
        discard();
    }

    // ---- The one attack / 唯一的一次攻击 ----

    @Override
    public void tick() {
        super.tick();
        if (isRemoved() || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        setVelocity(Vec3d.ZERO);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        // Only a live round: once it is decided (STOPPING) the pencil waits, harmless, for its removal.
        // 只在进行中的对局出手：对局已分胜负（STOPPING）后铅笔无害地等待被移除。
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        ServerPlayerEntity placer = creditedPlacer(world);
        Target target = findTarget(world, tip(), axis(), placer, game);
        if (target != null) {
            strike(world, placer, target);
            discard();
        }
    }

    /** A chosen victim and the visible point in the cone the tip flies at. / 选中的受害者及笔尖刺向的锥形内可见点。 */
    record Target(ServerPlayerEntity player, Vec3d aimPoint) {
    }

    /**
     * The nearest valid target (class comment), by distance from the tip to the body centre; null when none.
     * 最近的有效目标（见类注释），按笔尖到身体中心的距离；没有时为 null。
     */
    static @Nullable Target findTarget(ServerWorld world, Vec3d tip, Vec3d axis, @Nullable ServerPlayerEntity placer,
                                       GameWorldComponent game) {
        Target best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        double range = NatsumeShopRules.MISCHIEF_RANGE;
        for (ServerPlayerEntity candidate : world.getPlayers()) {
            if (NatsumeService.isNatsume(candidate) || !RoundParticipants.MINI_WITHER_TARGET.test(candidate, game)) {
                continue;
            }
            double distance = tip.squaredDistanceTo(candidate.getBoundingBox().getCenter());
            if (distance > range * range || distance >= bestDistance) {
                continue;
            }
            if (placer != null && (!SparkFactionApi.canAffectPlayer(placer, candidate, NatsumeShopRules.MISCHIEF_ID,
                    game) || !DirectSkillTargeting.allows(placer, candidate))) {
                continue;
            }
            Vec3d aim = visiblePointInCone(world, tip, axis, candidate);
            if (aim != null) {
                best = new Target(candidate, aim);
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * The first sight point (body centre, eye, feet; {@code MiniWitherTargeting.visiblePoint}'s order) inside the cone
     * and range with a clear COLLIDER line from the tip; null when none.
     * 第一个位于锥形与距离内、且从笔尖有无遮挡 COLLIDER 视线的采样点（身体中心、眼睛、脚下；与
     * {@code MiniWitherTargeting.visiblePoint} 顺序相同）；没有时为 null。
     */
    static @Nullable Vec3d visiblePointInCone(ServerWorld world, Vec3d tip, Vec3d axis, PlayerEntity target) {
        var points = PotionBlastGeometry.sightPoints(target.getPos(), target.getBoundingBox(), target.getEyeY());
        for (Vec3d point : new Vec3d[]{points.get(1), points.get(2), points.get(0)}) {
            Vec3d to = point.subtract(tip);
            if (NatsumeShopRules.mischiefReaches(axis.x, axis.y, axis.z, to.x, to.y, to.z)
                    && SeekerDamageRules.segmentClear(world, tip, point, null)) {
                return point;
            }
        }
        return null;
    }

    /** The stab (class comment). / 这一刺（见类注释）。 */
    private void strike(ServerWorld world, @Nullable ServerPlayerEntity placer, Target target) {
        ServerPlayerEntity victim = target.player();
        Vec3d tip = tip();
        Vec3d aim = target.aimPoint();
        world.playSound(null, tip.x, tip.y, tip.z, SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 0.6F, 1.6F);
        Vec3d step = aim.subtract(tip);
        for (int i = 1; i <= 6; i++) {
            Vec3d at = tip.add(step.multiply(i / 6.0D));
            world.spawnParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        // A stab crediting nobody must not carry the pencil in its source either (the Judge's pool immunity would
        // otherwise look for an owner the kill never named), as for the crimson skull.
        // 不记在任何人名下的一刺，其伤害来源也不得携带铅笔（否则法官在血量池上的免疫会去寻找击杀从未指明的主人），与赤首相同。
        DamageSource source = placer == null
                ? world.getDamageSources().create(DamageTypes.THROWN)
                : world.getDamageSources().thrown(this, placer);
        if (Attacks.landsOnPool(victim, placer, SparkDlcDeathReasons.MISCHIEF_PENCIL)) {
            BodyPart part = BodyHitboxes.resolve(null, victim, tip, aim).part();
            BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
            int healthBefore = pool.totalHealth();
            AttackOutcome outcome = Attacks.strike(BodyHit
                    .of(victim, source, placer, SparkDlcDeathReasons.MISCHIEF_PENCIL)
                    .unarmored(EnumSet.of(part), NatsumeShopRules.MISCHIEF_PART_DAMAGE)
                    .from(tip)
                    .build(), () -> GameFunctions.killPlayer(victim, true, placer,
                    SparkDlcDeathReasons.MISCHIEF_PENCIL));
            // Pain and bleeding are the wound's: a stab the victim's ward (health.ward) took whole has landed, but
            // left no wound. / 疼痛与出血属于伤口：被受害者的灵障（health.ward）整个承受的一刺算作落下，却没有留下伤口。
            if (outcome == AttackOutcome.WOUNDED && pool.totalHealth() < healthBefore) {
                BodyConditions.causePain(victim, NatsumeShopRules.MISCHIEF_PAIN_TICKS);
                BodyConditions.ensureBleeding(victim, part, NatsumeShopRules.MISCHIEF_MIN_BLEEDING_TIER,
                        placer == null || placer == victim ? null : placer.getUuid(),
                        SparkDlcDeathReasons.MISCHIEF_PENCIL);
            }
        } else {
            // Classic mode: the pencil never kills; the vanilla hurt (red flash, hurt sound) is all it shows.
            // 原模式：铅笔从不击杀；只表现原版受击（红闪、受击音）。
            world.sendEntityDamage(victim, source);
        }
        if (!victim.isAlive() || !GameFunctions.isPlayerPlayingAndAlive(victim)) {
            return;
        }
        victim.takeKnockback(NatsumeShopRules.MISCHIEF_KNOCKBACK, tip.x - victim.getX(), tip.z - victim.getZ());
        victim.velocityModified = true;
        victim.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,
                NatsumeShopRules.MISCHIEF_SLOWNESS_TICKS, NatsumeShopRules.MISCHIEF_SLOWNESS_AMPLIFIER), this);
    }

    /**
     * The placer, while she is online and still playing and alive: the target vetoes and the credit are hers. Null
     * once she is dead or out of the round: the stab then credits nobody.
     * 放置者（在线且仍在局存活时）：目标否决与击杀归属都以她为准。她死亡或离开对局后为 null：此时这一刺不记在任何人名下。
     */
    static @Nullable ServerPlayerEntity creditedPlacer(ServerWorld world, @Nullable UUID owner) {
        ServerPlayerEntity placer = owner == null ? null : world.getServer().getPlayerManager().getPlayer(owner);
        return placer != null && GameFunctions.isPlayerPlayingAndAlive(placer) ? placer : null;
    }

    private @Nullable ServerPlayerEntity creditedPlacer(ServerWorld world) {
        return creditedPlacer(world, ownerUuid());
    }
}
