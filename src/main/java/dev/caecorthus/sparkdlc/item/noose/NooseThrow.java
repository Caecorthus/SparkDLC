package dev.caecorthus.sparkdlc.item.noose;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.rope.RopeTargeting;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Server authority of a thrown Noose (owner 2026-12-04). A right-click that is not aimed at a block throws the noose
 * ({@link #toss}): the thrower passes the placement gate ({@link NooseTargeting#mayPlace}) and has fewer than
 * {@link NooseRules#MAX_ACTIVE_PER_OWNER} nooses hanging or flying; one is consumed, the item cools down for
 * {@link NooseRules#THROW_COOLDOWN_TICKS}. The projectile ({@link NooseProjectileEntity}) passes through entities. On its
 * first block ({@link #land}) it hangs a noose exactly like a direct placement ({@link NoosePlacement#hang}), tied at the
 * point it struck, when it struck a DOWN face, the spot passes {@link NoosePlacement#isValidHangSpot} (the placer's
 * reach and sight do not apply to a landing), the thrower is still an online living participant of an ACTIVE round and has fewer than the cap
 * hanging; otherwise it drops as one noose item just outside the struck face. In-flight throws vanish without a drop at
 * the round's finish and on the thrower's reset ({@link NooseService}).
 * 投掷套绳的服务端权威逻辑（所有者 2026-12-04）。没有对准方块的右键会把套绳扔出（{@link #toss}）：投掷者须通过放置门槛
 * （{@link NooseTargeting#mayPlace}），且挂着与飞行中的套绳合计少于 {@link NooseRules#MAX_ACTIVE_PER_OWNER}；消耗一个，物品冷却
 * {@link NooseRules#THROW_COOLDOWN_TICKS}。投掷物（{@link NooseProjectileEntity}）穿过实体。撞到第一个方块时（{@link #land}），若撞到的是
 * DOWN 面（套绳系在撞击点上）、位置满足 {@link NoosePlacement#isValidHangSpot}（落地不检查放置者的距离与视线）、投掷者仍是 ACTIVE 回合中在线存活的参与者
 * 且挂着的套绳少于上限，就与直接放置完全相同地挂上套绳（{@link NoosePlacement#hang}）；否则在被撞面外侧掉落一个套绳物品。对局结束
 * 与投掷者重置时，飞行中的套绳直接消失、不掉落（{@link NooseService}）。
 */
final class NooseThrow {
    private NooseThrow() {
    }

    /** Server half of {@code NooseItem.use}. / {@code NooseItem.use} 的服务端部分。 */
    static TypedActionResult<ItemStack> toss(ServerPlayerEntity thrower, Hand hand) {
        ItemStack stack = thrower.getStackInHand(hand);
        if (!(stack.getItem() instanceof NooseItem)) {
            return TypedActionResult.pass(stack);
        }
        if (!NooseTargeting.mayPlace(thrower)) {
            actionBar(thrower, NoosePlacement.BLOCKED_KEY);
            return TypedActionResult.fail(stack);
        }
        ServerWorld world = thrower.getServerWorld();
        MinecraftServer server = world.getServer();
        if (NoosePlacement.activeCount(server, thrower.getUuid()) + inFlightCount(server, thrower.getUuid())
                >= NooseRules.MAX_ACTIVE_PER_OWNER) {
            actionBar(thrower, NoosePlacement.LIMIT_KEY);
            return TypedActionResult.fail(stack);
        }
        NooseProjectileEntity projectile = new NooseProjectileEntity(world, thrower);
        projectile.setItem(stack.copyWithCount(1));
        projectile.setVelocity(thrower, thrower.getPitch(), thrower.getYaw(), 0.0F, NooseRules.THROW_SPEED,
                NooseRules.THROW_DIVERGENCE);
        if (!world.spawnEntity(projectile)) {
            return TypedActionResult.fail(stack);
        }
        world.playSound(null, thrower.getX(), thrower.getY(), thrower.getZ(), SoundEvents.ENTITY_FISHING_BOBBER_THROW,
                SoundCategory.PLAYERS, 0.5F, 0.4F / (world.getRandom().nextFloat() * 0.4F + 0.8F));
        thrower.getItemCooldownManager().set(stack.getItem(), NooseRules.THROW_COOLDOWN_TICKS);
        thrower.incrementStat(Stats.USED.getOrCreateStat(stack.getItem()));
        stack.decrementUnlessCreative(1, thrower);
        return TypedActionResult.consume(stack);
    }

    /** The projectile struck {@code hit}: hang there or drop. / 投掷物撞到 {@code hit}：挂上或掉落。 */
    static void land(ServerWorld world, NooseProjectileEntity projectile, BlockHitResult hit) {
        Direction side = hit.getSide();
        ServerPlayerEntity thrower = onlineThrower(world, projectile);
        BlockPos support = hit.getBlockPos();
        // Tied where it struck, like the static rope's thrown core. / 系在撞击点上，与包芯静力绳投出的钢芯相同。
        Vec3d position = NoosePlacement.hangPosition(hit.getPos());
        if (side == Direction.DOWN && thrower != null && mayHang(world, thrower, support, position)) {
            if (NoosePlacement.hang(world, thrower, support, position) != null) {
                projectile.discard();
                actionBar(thrower, NoosePlacement.PLACED_KEY);
                return;
            }
        }
        Vec3d normal = Vec3d.of(side.getVector());
        drop(world, projectile, hit.getPos().add(normal.multiply(NooseRules.DROP_FACE_OFFSET)));
    }

    /**
     * Drops the projectile's noose as an item centred on {@code at} (no random toss) and removes the projectile.
     * 以 {@code at} 为中心把投掷物的套绳作为物品掉落（不带随机抛出速度），并移除投掷物。
     */
    static void drop(ServerWorld world, NooseProjectileEntity projectile, Vec3d at) {
        ItemStack stack = projectile.getStack().isEmpty() ? new ItemStack(SparkDlcItems.noose())
                : projectile.getStack().copyWithCount(1);
        projectile.discard();
        // The item entity's position is its feet; half its height lower keeps it centred on the face point.
        // 物品实体的位置是其底部；下移半个高度使其中心落在该点上。
        ItemEntity item = new ItemEntity(world, at.x, at.y - 0.125D, at.z, stack, 0.0D, 0.0D, 0.0D);
        item.setToDefaultPickupDelay();
        world.spawnEntity(item);
    }

    /** In-flight throws of {@code owner} in every world. / 该投掷者在所有世界中飞行中的套绳数。 */
    static int inFlightCount(MinecraftServer server, UUID owner) {
        int count = 0;
        for (ServerWorld world : server.getWorlds()) {
            count += world.getEntitiesByType(TypeFilter.instanceOf(NooseProjectileEntity.class),
                    projectile -> !projectile.isRemoved() && projectile.isThrownBy(owner)).size();
        }
        return count;
    }

    /**
     * The landing gate: an ACTIVE round, a thrower who is still an online living participant (a stun or hold at
     * landing time does not matter, the throw already left the hand), a valid spot and room under the cap.
     * 落地门槛：回合处于 ACTIVE，投掷者仍是在线存活的参与者（落地时是否被眩晕或定身无关，套绳早已出手），位置有效且未达上限。
     */
    private static boolean mayHang(ServerWorld world, ServerPlayerEntity thrower, BlockPos support, Vec3d position) {
        return NooseTargeting.isActiveRound(GameWorldComponent.KEY.get(world))
                && RopeTargeting.isParticipant(thrower)
                && NoosePlacement.isValidHangSpot(world, support, position)
                && NoosePlacement.activeCount(world.getServer(), thrower.getUuid()) < NooseRules.MAX_ACTIVE_PER_OWNER;
    }

    @Nullable
    private static ServerPlayerEntity onlineThrower(ServerWorld world, NooseProjectileEntity projectile) {
        UUID thrower = projectile.thrower();
        return thrower == null ? null : world.getServer().getPlayerManager().getPlayer(thrower);
    }

    private static void actionBar(ServerPlayerEntity player, String key) {
        player.sendMessage(Text.translatable(key), true);
    }
}
