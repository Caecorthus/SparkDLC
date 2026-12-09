package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtEffigy;
import net.minecraft.entity.Entity;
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
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Arm;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The Effigy art's decoy ({@code sparkdlc:sack_ghost_effigy}): a figure with the look of whoever used the art, which
 * walks at a victim and pounces. The owner's UUID and name are tracked on purpose: the effigy is meant to pass for its
 * owner, so every client draws it with the owner's skin. It cannot be hurt, pushed or saved: a weapon may be swung at
 * it like at anything else, and nothing happens. Its movement, 30 s life and pounce are its brain's
 * ({@link GhostArtEffigy}), which moves it kinematically (no clipping, no gravity, no velocity) like the Partygoer.
 * 替身草人诡物的诱饵（{@code sparkdlc:sack_ghost_effigy}）：外观与使用诡物者相同的人形，会走向受害者并扑上去。主人的 UUID 与名字
 * 是有意同步的：草人本就要冒充主人，因此每个客户端都用主人的皮肤绘制它。它不会受伤、不会被推动、不会被保存：武器可以像对其他东西一样
 * 朝它挥动，但什么都不会发生。它的移动、30 秒寿命与扑击由其大脑（{@link GhostArtEffigy}）负责，像派对客一样做运动学位移
 * （无碰撞、无重力、无速度）。
 */
public class SackGhostEffigyEntity extends LivingEntity {
    private static final TrackedData<Optional<UUID>> OWNER = DataTracker.registerData(
            SackGhostEffigyEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<String> OWNER_NAME = DataTracker.registerData(
            SackGhostEffigyEntity.class, TrackedDataHandlerRegistry.STRING);

    /** Server only; an effigy without one (it never persists) removes itself. / 仅服务端；没有大脑的草人（它从不持久化）自行移除。 */
    private @Nullable GhostArtEffigy brain;

    public SackGhostEffigyEntity(EntityType<? extends LivingEntity> type, World world) {
        super(type, world);
        this.noClip = true;
        this.setNoGravity(true);
    }

    public void setBrain(@Nullable GhostArtEffigy brain) {
        this.brain = brain;
    }

    public @Nullable GhostArtEffigy brain() {
        return brain;
    }

    @Override
    public void tick() {
        this.noClip = true;
        this.setVelocity(Vec3d.ZERO);
        super.tick();
        if (getWorld() instanceof ServerWorld && !isRemoved()) {
            if (brain == null) {
                discard();
                return;
            }
            brain.tick();
        }
    }

    @Override
    public void takeKnockback(double strength, double x, double z) {
    }

    @Override
    public void pushAwayFrom(Entity entity) {
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return LivingEntity.createLivingAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, SackGhostRules.EFFIGY_SPEED)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(OWNER, Optional.empty());
        builder.add(OWNER_NAME, "");
    }

    /** Whose look the effigy copies; tracked to every client. / 草人模仿谁的外观；同步给每个客户端。 */
    public void setOwner(@Nullable UUID owner, @Nullable String name) {
        dataTracker.set(OWNER, Optional.ofNullable(owner));
        dataTracker.set(OWNER_NAME, name == null ? "" : name);
    }

    public @Nullable UUID ownerUuid() {
        return dataTracker.get(OWNER).orElse(null);
    }

    public String ownerName() {
        return dataTracker.get(OWNER_NAME);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isOf(DamageTypes.GENERIC_KILL) || source.isOf(DamageTypes.OUT_OF_WORLD)) {
            discard();
            return true;
        }
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.isOf(DamageTypes.GENERIC_KILL) && !source.isOf(DamageTypes.OUT_OF_WORLD);
    }

    @Override
    public boolean canTakeDamage() {
        return false;
    }

    @Override
    public void kill() {
        discard();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushAway(Entity entity) {
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    public Iterable<ItemStack> getArmorItems() {
        return List.of();
    }

    @Override
    public ItemStack getEquippedStack(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void equipStack(EquipmentSlot slot, ItemStack stack) {
    }

    @Override
    public Arm getMainArm() {
        return Arm.RIGHT;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
    }
}
