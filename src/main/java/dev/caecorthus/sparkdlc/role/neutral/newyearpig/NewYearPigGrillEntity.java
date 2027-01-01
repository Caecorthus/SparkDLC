package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One grill per round. Claims live on the grill, not on players who can disconnect or respawn.
 * 每局一个烤架。领取记录跟着烤架，不跟着可能断线或重生的玩家。
 */
public final class NewYearPigGrillEntity extends Entity {
    private static final TrackedData<ItemStack> HEAD_STACK = DataTracker.registerData(
            NewYearPigGrillEntity.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static final RoundParticipants.Profile CLAIMANT = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE, RoundParticipants.Gate.NOT_ACTIVE_WRAITH);
    private final Set<UUID> served = new HashSet<>();

    public NewYearPigGrillEntity(EntityType<? extends NewYearPigGrillEntity> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    /** The round owns cleanup. A second death must not reset claims. / 对局负责清理。再次死亡不能重置领取记录。 */
    @Nullable
    public static NewYearPigGrillEntity spawn(ServerPlayerEntity pig) {
        ServerWorld world = pig.getServerWorld();
        EntityType<NewYearPigGrillEntity> type = SparkDlcEntities.newYearPigGrill();
        List<? extends NewYearPigGrillEntity> existing = world.getEntitiesByType(type, Entity::isAlive);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }
        NewYearPigGrillEntity grill = new NewYearPigGrillEntity(type, world);
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.set(DataComponentTypes.PROFILE, new ProfileComponent(pig.getGameProfile()));
        grill.dataTracker.set(HEAD_STACK, head);
        grill.setPosition(pig.getPos());
        return world.spawnEntity(grill) ? grill : null;
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (getWorld().isClient()) {
            return ActionResult.CONSUME;
        }
        if (!(player instanceof ServerPlayerEntity serverPlayer) || !canClaim(serverPlayer)) {
            return ActionResult.FAIL;
        }
        if (!LimitedInventoryDelivery.insertInShownSlot(serverPlayer, new ItemStack(Items.COOKED_PORKCHOP))) {
            return ActionResult.FAIL;
        }
        served.add(player.getUuid());
        return ActionResult.CONSUME;
    }

    private boolean canClaim(ServerPlayerEntity player) {
        return !isRemoved() && !served.contains(player.getUuid()) && CLAIMANT.test(player)
                && player.canInteractWithEntityIn(getBoundingBox(), 0.0D) && player.canSee(this);
    }

    /** Vanilla targets right-clicks with canHit, independently of collision. / 原版用 canHit 选中右键目标，与碰撞无关。 */
    @Override
    public boolean canHit() {
        return !isRemoved();
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(HEAD_STACK, ItemStack.EMPTY);
    }

    /** Late viewers need the borrowed skin even after the NPC leaves the world.
     *  后到的玩家也要看到生前借用的皮肤，此时年猪已离开世界。 */
    public @Nullable ProfileComponent headProfile() {
        return dataTracker.get(HEAD_STACK).get(DataComponentTypes.PROFILE);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
