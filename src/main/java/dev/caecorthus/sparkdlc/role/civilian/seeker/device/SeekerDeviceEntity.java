package dev.caecorthus.sparkdlc.role.civilian.seeker.device;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerDeviceKind;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypeFilter;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Frozen contract base for Seeker devices. Owner UUID and match id are server-only fields, never in the DataTracker,
 * so no client can learn who owns a device from the entity (the owner recognises its own devices through its
 * owner-only component; a police-channel member is told whose camera it may watch only by the tablet's camera rows,
 * under the police channel's identity rule).
 * Devices never take vanilla damage: every break goes through an explicit seam into
 * {@code SeekerDeviceService.breakDevice}. They are ray-targetable ({@link #canHit()}) with a small margin, but
 * projectiles pass through them, players are never blocked or pushed, and nothing is saved. The server discards a
 * device on its own when the round, the owner of record, the match binding or the owner's reference to it is gone.
 * 搜寻者设备的冻结契约基类。拥有者 UUID 与对局 id 仅存在于服务端，从不进入 DataTracker，任何客户端都无法得知设备归属
 * （拥有者通过自己的仅拥有者组件识别自己的设备；义警频道成员只能经平板的摄像头行、按义警频道的身份规则得知可观看的摄像头
 * 属于谁）。设备从不承受原版伤害：所有损坏都经显式接缝进入
 * {@code SeekerDeviceService.breakDevice}。它们可被射线选中（余量很小），但投射物会直接穿过，不阻挡也不推动玩家，
 * 且从不存盘。当对局、记录中的拥有者、对局绑定或拥有者对它的引用消失时，服务端会自行移除设备。
 *
 * <p>Guest devices (2026-12-04). A placed device of another feature may extend this class only to be broken exactly as
 * the Seeker's remote car is (owner: "破坏是同搜查者小车的破坏机制"): every {@code SeekerDeviceHits} entry, the
 * client nearest-wins wrappers ({@code SeekerDeviceRaycast}) and every other weapon that weighs Seeker devices on its
 * line (the Hunter shotgun, the Black Raven crow, the Magician puppets, the Swordfish, the M1903A4 and so on) then
 * reach it with the same gate ({@code SeekerDamageRules.mayBreak}, its {@link #ownerUuid()} as the proxy target) and
 * the same geometry. Such a device answers {@link #isGuestDevice()} true, replaces the Seeker self-check
 * ({@link #passesServerSelfCheck}) and is broken through {@link #breakAsGuest}: {@code SeekerDeviceService.breakDevice}
 * hands it over before any Seeker bookkeeping (session, state, replay, mark, chat, break sound). Its {@link #kind()} is
 * never read for that bookkeeping; the Seeker's instinct outline skips guests. The first guest is 夏目安安's Mischief
 * pencil ({@code role.killer.natsume.NatsumeMischiefPencilEntity}).
 * <p>访客设备（2026-12-04）。其他功能的放置类装置可以继承本类，只为了与搜寻者遥控小车被打坏的方式完全相同（所有者：
 * 「破坏是同搜查者小车的破坏机制」）：所有 {@code SeekerDeviceHits} 入口、客户端“最近者命中”包装（{@code SeekerDeviceRaycast}）
 * 以及其他在弹道上考虑搜寻者设备的武器（猎人双管猎枪、黑鸦乌鸦、魔术师皮套、剑鱼、M1903A4 等）都会以相同门槛
 * （{@code SeekerDamageRules.mayBreak}，以其 {@link #ownerUuid()} 为代理目标）与相同几何触及它。这类设备的
 * {@link #isGuestDevice()} 为真，用自己的自检替换搜寻者自检（{@link #passesServerSelfCheck}），并经 {@link #breakAsGuest} 被打坏：
 * {@code SeekerDeviceService.breakDevice} 在任何搜寻者记账（会话、状态、回放、标记、聊天、损坏音效）之前把它交出去。
 * 记账从不读取其 {@link #kind()}；搜寻者本能描边跳过访客设备。第一个访客设备是夏目安安的捣蛋鬼
 * （{@code role.killer.natsume.NatsumeMischiefPencilEntity}）。</p>
 */
public abstract class SeekerDeviceEntity extends Entity {
    @Nullable
    private UUID ownerUuid;
    @Nullable
    private String matchId;

    protected SeekerDeviceEntity(EntityType<?> type, World world) {
        super(type, world);
    }

    public abstract SeekerDeviceKind kind();

    /** Aiming margin added to the hit box by ray weapons. / 射线武器瞄准时附加到命中箱的余量。 */
    public abstract double targetingMargin();

    /** Server only. / 仅服务端。 */
    @Nullable
    public UUID ownerUuid() {
        return ownerUuid;
    }

    /** Server only. / 仅服务端。 */
    @Nullable
    public String matchId() {
        return matchId;
    }

    /** Server only; called once at spawn. / 仅服务端；生成时调用一次。 */
    public void setOwner(UUID ownerUuid, @Nullable String matchId) {
        this.ownerUuid = ownerUuid;
        this.matchId = matchId;
    }

    /**
     * Whether this is a guest device of another feature (class comment); the Seeker's car and cameras are not.
     * 是否为其他功能的访客设备（见类注释）；搜寻者的小车与摄像头不是。
     */
    public boolean isGuestDevice() {
        return false;
    }

    /**
     * Guest devices only, both sides: the placer as synced to clients, so the placer's own client never picks its own
     * guest device on a weapon line ({@code SeekerDeviceRaycast.isOwnDevice}). Seeker devices answer null: their
     * ownership stays server-only and owner-only.
     * 仅访客设备、两端可用：同步给客户端的放置者，使放置者自己的客户端在武器线上从不选中自己的访客设备
     * （{@code SeekerDeviceRaycast.isOwnDevice}）。搜寻者设备返回 null：其归属仍只在服务端、只同步给拥有者本人。
     */
    @Nullable
    public UUID guestPlacerUuid() {
        return null;
    }

    /**
     * Guest devices only, server only: the break itself, called by {@code SeekerDeviceService.breakDevice} for every
     * accepted hit instead of the Seeker bookkeeping. The default just removes the entity.
     * 仅访客设备、仅服务端：打坏本身，由 {@code SeekerDeviceService.breakDevice} 对每次被接受的命中调用，取代搜寻者记账。
     * 默认只移除实体。
     */
    public void breakAsGuest(SeekerBreakSource source, @Nullable ServerPlayerEntity breaker) {
        discard();
    }

    /** Server only: whether this device belongs to {@code player}. / 仅服务端：该设备是否属于该玩家。 */
    public boolean isOwnedBy(@Nullable UUID player) {
        return player != null && player.equals(ownerUuid);
    }

    /** Round-end sweep of every Seeker device in the world. / 回合结束时清扫该世界中的所有搜寻者设备。 */
    public static void discardAll(ServerWorld world) {
        List<? extends SeekerDeviceEntity> devices = world.getEntitiesByType(
                TypeFilter.instanceOf(SeekerDeviceEntity.class), EntityPredicates.VALID_ENTITY);
        for (SeekerDeviceEntity device : devices) {
            device.discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!isRemoved() && getWorld() instanceof ServerWorld serverWorld && !passesServerSelfCheck(serverWorld)) {
            discard();
        }
    }

    /**
     * Server self-check: round running, owner online and still the owner of record, same match binding, and the
     * owner's component still references this entity (the deployed car, or any one of the owner's cameras; otherwise
     * it is an orphan). Silent: state bookkeeping for a lost car is WP-02's device-existence step.
     * 服务端自检：对局进行中、拥有者在线且仍为记录中的拥有者、对局绑定一致、拥有者组件仍引用本实体
     * （已部署的小车，或拥有者任意一台摄像头；否则为孤儿）。
     * 静默执行：丢失小车的状态处理属于 WP-02 的设备存在性步骤。
     * A device of another feature overrides this with its own rule: a guest device (class comment), and the Noose,
     * which borrows the Seeker break pipeline.
     * 其他功能的设备以自己的规则覆盖此判定：访客设备（见类注释），以及借用搜寻者损坏管线的套绳。
     */
    protected boolean passesServerSelfCheck(ServerWorld world) {
        if (ownerUuid == null || !GameWorldComponent.KEY.get(world).isRunning()) {
            return false;
        }
        String currentMatch = SeekerTargeting.currentMatchId(world);
        if (currentMatch == null || !Objects.equals(currentMatch, matchId)) {
            return false;
        }
        ServerPlayerEntity owner = world.getServer().getPlayerManager().getPlayer(ownerUuid);
        if (owner == null || !SeekerTargeting.isOwnerOfRecord(owner)) {
            return false;
        }
        return SeekerDeviceService.isReferenced(SeekerStatusComponent.KEY.get(owner), this);
    }

    // ---- Hit geometry: ray-targetable with a small margin, never a projectile or collision obstacle ----

    @Override
    public boolean canHit() {
        return !isRemoved();
    }

    @Override
    public float getTargetingMargin() {
        return (float) targetingMargin();
    }

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    public boolean isImmuneToExplosion(Explosion explosion) {
        return true;
    }

    /** Every break goes through {@code SeekerDeviceService.breakDevice}. / 所有损坏都经显式接缝处理。 */
    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected MoveEffect getMoveEffect() {
        return MoveEffect.NONE;
    }

    @Override
    public boolean canUsePortals(boolean allowVehicles) {
        return false;
    }

    @Override
    public boolean doesRenderOnFire() {
        return false;
    }

    // ---- Persistence and rendering ----

    @Override
    public boolean shouldSave() {
        return false;
    }

    /** Small boxes would stop rendering ~16 blocks away; keep devices and outlines to 64. / 保持 64 格渲染距离。 */
    @Override
    public boolean shouldRender(double distance) {
        return distance < SeekerRules.DEVICE_RENDER_DISTANCE_SQUARED;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
