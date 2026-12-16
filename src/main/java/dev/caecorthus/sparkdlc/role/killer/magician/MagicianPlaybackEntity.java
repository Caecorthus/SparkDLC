package dev.caecorthus.sparkdlc.role.killer.magician;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * 魔术师可见皮套；原版伤害全部免疫，武器包由管理器显式收束。
 * The owner (the Magician) is a server-only field and never tracked: a tracked owner UUID would let any client name the
 * Magician from its puppet. Clients see only the copied player's UUID and name.
 * 主人（魔术师）是仅服务端字段且从不追踪同步：同步主人 UUID 会让任何客户端从皮套认出魔术师。客户端只能看到被复制玩家的 UUID 与名字。
 */
public class MagicianPlaybackEntity extends LivingEntity {
    private static final TrackedData<Optional<UUID>> DISGUISE = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<String> NAME = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Boolean> USING = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> ACTIVE_OFF_HAND = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> USE_LEFT = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> SITTING = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> SWING_SEQUENCE = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> SWING_OFF_HAND = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    /**
     * Synced to every tracking client: this puppet is a body another feature holds
     * ({@link MagicianPlaybackManager#spawnHeldPuppet}, the Sack Ghost's realm body), never a Magician's playback. Held
     * bodies are public (everyone sees them outlined), so this tells nothing about a Magician. Registered last, so a
     * client of an older server simply reads false.
     * 同步给每个追踪的客户端：该皮套是其他功能持有的身体（{@link MagicianPlaybackManager#spawnHeldPuppet}，布袋鬼里世界的本体），
     * 绝不是魔术师的回放。被持有的身体是公开的（所有人都能看到其描边），因此它不会透露任何魔术师的信息。最后注册，连接旧服务端的
     * 客户端读到的就是 false。
     */
    private static final TrackedData<Boolean> HELD_BODY = DataTracker.registerData(MagicianPlaybackEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private final ItemStack[] armor = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
    private ItemStack main = ItemStack.EMPTY, off = ItemStack.EMPTY;
    private @Nullable UUID owner;
    /** Client puppet renderer only, for one draw; see {@link #setDrawnSeated}. / 仅客户端皮套渲染器在一次绘制内设置。 */
    private boolean drawnSeated;
    public MagicianPlaybackEntity(EntityType<? extends LivingEntity> type, World world) { super(type, world); noClip = true; setNoGravity(true); }
    @Override protected void initDataTracker(DataTracker.Builder b) { super.initDataTracker(b); b.add(DISGUISE, Optional.empty()); b.add(NAME, ""); b.add(USING, false); b.add(ACTIVE_OFF_HAND, false); b.add(USE_LEFT, 0); b.add(SITTING, false); b.add(SWING_SEQUENCE, 0); b.add(SWING_OFF_HAND, false); b.add(HELD_BODY, false); }
    /** Server: marks a held body before it is spawned; see {@link #HELD_BODY}. / 服务端：生成前标记为被持有的身体；见 {@link #HELD_BODY}。 */
    void markHeldBody() { dataTracker.set(HELD_BODY, true); }
    /** Both sides: whether this puppet is a held body (synced). / 两端：该皮套是否为被持有的身体（已同步）。 */
    public boolean isHeldBody() { return dataTracker.get(HELD_BODY); }
    public void setIdentity(@Nullable UUID owner, @Nullable UUID disguise, String name) { this.owner = owner; dataTracker.set(DISGUISE, Optional.ofNullable(disguise)); dataTracker.set(NAME, name == null ? "" : name); }
    /** Server only; always null on the client. / 仅服务端；客户端上恒为 null。 */
    public @Nullable UUID owner() { return owner; }
    public UUID disguise() { return dataTracker.get(DISGUISE).orElse(null); }
    public String disguiseName() { return dataTracker.get(NAME); }
    public void clearEquipment() { main=ItemStack.EMPTY; off=ItemStack.EMPTY; for(int i=0;i<armor.length;i++) armor[i]=ItemStack.EMPTY; }
    public void setReplayUseState(boolean using, @Nullable Hand hand) { dataTracker.set(USING, using && hand != null); dataTracker.set(ACTIVE_OFF_HAND, hand == Hand.OFF_HAND); }
    public boolean isReplayUsingItem() { return dataTracker.get(USING); }
    public Hand getReplayActiveHand() { return dataTracker.get(ACTIVE_OFF_HAND) ? Hand.OFF_HAND : Hand.MAIN_HAND; }
    public void setReplayItemUseTimeLeft(int ticks) { dataTracker.set(USE_LEFT, Math.max(0, ticks)); }
    public int getReplayItemUseTimeLeft() { return Math.max(0, dataTracker.get(USE_LEFT)); }
    public void setReplaySitting(boolean sitting) { dataTracker.set(SITTING, sitting); }
    public boolean isReplaySitting() { return dataTracker.get(SITTING); }
    /**
     * Client puppet renderer only (entity render protocol, 2026-10-25): while it draws a seated replay frame,
     * {@link #hasVehicle()} reads true, as it does for a seated player, so vanilla's riding inputs and animation packs
     * (Entity Model Features with Fresh Animations reads is_riding live from it) pose the puppet seated. A puppet never
     * really rides, so ticking, collision and the server never see it set.
     * 仅客户端皮套渲染器使用（实体渲染协议，2026-10-25）：绘制坐姿回放帧期间 {@link #hasVehicle()} 为真，与坐着的玩家相同，
     * 原版骑乘输入与动画包（Entity Model Features 配合 Fresh Animations 实时读取 is_riding）因此给皮套摆出坐姿。皮套从不真正
     * 骑乘，因此 tick、碰撞与服务端都不会看到它被设置。
     */
    public void setDrawnSeated(boolean seated) { drawnSeated = seated; }
    @Override public boolean hasVehicle() { return drawnSeated || super.hasVehicle(); }
    public void playReplaySwing(Hand hand) { dataTracker.set(SWING_OFF_HAND, hand == Hand.OFF_HAND); dataTracker.set(SWING_SEQUENCE, dataTracker.get(SWING_SEQUENCE) + 1); swingHand(hand); }
    // 自定义 LivingEntity 不会自动继承玩家的使用状态；客户端渲染时补齐，服务端仍保持真实状态。
    @Override public boolean isUsingItem() { return getWorld().isClient() && isReplayUsingItem() || super.isUsingItem(); }
    @Override public Hand getActiveHand() { return getWorld().isClient() && isReplayUsingItem() ? getReplayActiveHand() : super.getActiveHand(); }
    @Override public ItemStack getActiveItem() { return getWorld().isClient() && isReplayUsingItem() ? getStackInHand(getReplayActiveHand()) : super.getActiveItem(); }
    @Override public int getItemUseTimeLeft() { return getWorld().isClient() && isReplayUsingItem() ? getReplayItemUseTimeLeft() : super.getItemUseTimeLeft(); }
    @Override public int getItemUseTime() { return getWorld().isClient() && isReplayUsingItem() ? Math.max(0, getActiveItem().getMaxUseTime(this) - getReplayItemUseTimeLeft()) : super.getItemUseTime(); }
    // Vanilla damage never hurts a puppet, so it answers false unless the host of a held one took the hit.
    // 原版伤害从不伤及皮套，因此返回 false；除非被持有皮套的持有方承受了这次受击。
    @Override public boolean damage(DamageSource source, float amount) { if (source.isOf(DamageTypes.GENERIC_KILL) || source.isOf(DamageTypes.OUT_OF_WORLD)) { discard(); return true; } return MagicianPlaybackManager.damageHeldPuppet(this, source, amount); }
    @Override public boolean isInvulnerableTo(DamageSource source) { return !source.isOf(DamageTypes.GENERIC_KILL) && !source.isOf(DamageTypes.OUT_OF_WORLD); }
    @Override public boolean canTakeDamage() { return false; }
    @Override public void kill() { discard(); }
    /**
     * The copied player's body for the replayed pose (forum T-0051), so every hit test, crosshair pick and eye position
     * that reads this box matches the player; scale (Childish) still applies on top.
     * 回放姿态下被复制玩家的身体尺寸（论坛 T-0051），使所有读取该碰撞箱的命中判定、准星选取与眼部位置与玩家一致；体型缩放
     * （幼稚）仍叠加其上。
     */
    @Override protected EntityDimensions getBaseDimensions(EntityPose pose) { return MagicianPuppetBodySize.playerDimensions(pose); }
    /**
     * A lying puppet (a held body in {@link EntityPose#SLEEPING}; a playback never sleeps): vanilla gives every sleeper
     * a 0.2 cube, so the box is the lying body itself, and every hit test that reads the box matches what is drawn.
     * The puppet uses no bed (no sleeping position: nothing is occupied, and a broken bed wakes nobody); the direction
     * its head points to is its yaw, which the spawn packet already carries.
     * 躺卧的皮套（{@link EntityPose#SLEEPING} 的被持有身体；播放中的皮套从不睡觉）：原版给所有睡眠者 0.2 的立方体，因此这里
     * 改用躺卧身体本身的碰撞箱，使所有读取碰撞箱的命中判定与画面一致。皮套不占用床（没有睡眠位置：不占任何床位，床被破坏也不会
     * 唤醒谁）；头的朝向就是它的偏航角，生成数据包本就携带。
     */
    @Override protected Box calculateBoundingBox() { return isInPose(EntityPose.SLEEPING) ? MagicianPuppetBodySize.lyingBox(getPos(), lyingDirection(), getScale()) : super.calculateBoundingBox(); }
    /** The direction from the feet to the head of a lying puppet. / 躺卧皮套从脚到头的方向。 */
    public Direction lyingDirection() { return Direction.fromRotation(getYaw()); }
    /** Vanilla's renderer and camera read this to lay a sleeper down. / 原版渲染与镜头据此让睡眠者躺下。 */
    @Override public @Nullable Direction getSleepingDirection() { return isInPose(EntityPose.SLEEPING) ? lyingDirection() : super.getSleepingDirection(); }
    // The yaw can arrive after the position (spawn packet), so a lying box is re-made every tick.
    // 偏航角可能晚于位置到达（生成数据包），因此躺卧碰撞箱每 tick 重算。
    @Override public void tick() { super.tick(); if (isInPose(EntityPose.SLEEPING)) setBoundingBox(calculateBoundingBox()); }
    @Override public boolean isPushedByFluids() { return false; }
    @Override protected void pushAway(Entity entity) {}
    @Override public boolean isPushable() { return false; }
    @Override public Iterable<ItemStack> getArmorItems() { return java.util.List.of(armor); }
    @Override public ItemStack getEquippedStack(EquipmentSlot slot) { return switch(slot) { case MAINHAND -> main; case OFFHAND -> off; case FEET -> armor[0]; case LEGS -> armor[1]; case CHEST -> armor[2]; case HEAD -> armor[3]; default -> ItemStack.EMPTY; }; }
    @Override public void equipStack(EquipmentSlot slot, ItemStack stack) { ItemStack c=stack.copy(); switch(slot) { case MAINHAND -> main=c; case OFFHAND -> off=c; case FEET -> armor[0]=c; case LEGS -> armor[1]=c; case CHEST -> armor[2]=c; case HEAD -> armor[3]=c; default -> {} } }
    @Override public Arm getMainArm() { return Arm.RIGHT; }
    @Override public boolean shouldSave() { return false; }
    public static DefaultAttributeContainer.Builder createAttributes() { return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 999999.0); }
    @Override public void writeCustomDataToNbt(NbtCompound nbt) { if(owner()!=null) nbt.putUuid("Owner", owner()); if(disguise()!=null) nbt.putUuid("Disguise", disguise()); nbt.putString("Name", disguiseName()); }
    @Override public void readCustomDataFromNbt(NbtCompound nbt) { setIdentity(nbt.containsUuid("Owner")?nbt.getUuid("Owner"):null, nbt.containsUuid("Disguise")?nbt.getUuid("Disguise"):null, nbt.getString("Name")); }
}
