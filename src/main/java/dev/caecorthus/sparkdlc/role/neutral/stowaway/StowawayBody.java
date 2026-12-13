package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.Optional;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;
import org.jetbrains.annotations.Nullable;

/**
 * The camouflaged Stowaway's thin body on both sides (owner 2026-12-12, "碰撞体积和受击判定也减少一半"): while
 * {@link StowawaySkills#isCamouflaged} holds, the player's box is {@link StowawayRules#CAMOUFLAGE_WIDTH_SCALE} as wide
 * (height and eyes unchanged), so the collision box and every hit test that reads the box (knives, Wathe's client-side
 * gun pick, the server's straight shots) match the halved model and the Stowaway can stand flush against a wall.
 * Health mode's body-part hitboxes do not read the box: they turn with the body, so they copy the model exactly and
 * are halved front to back only ({@code BodyHitboxes.registerDepthScale}, registered in {@link StowawaySkills}),
 * on both sides and in the recorded pose history. A Minecraft entity box is an axis-aligned square (one width for X and Z), so the model's
 * facing-relative depth cannot be copied exactly: a facing-dependent box would rotate into walls whenever the player
 * turns. Halving the width on both axes is the stable choice; seen from the side a camouflaged Stowaway is a narrower
 * target, which the owner accepted.
 * <p>{@code PlayerEntityStowawayBodyMixin} scales {@code getBaseDimensions}; {@link #refresh} is called every tick on
 * both sides ({@link StowawayPlayerComponent}) and right where the camouflage changes, and recalculates the cached
 * box whenever {@link #isThin} flips, which also covers the predicate's other inputs (death, a role change, the
 * round's end). The camouflage itself is synced to every client, so no packet of its own is needed. When the box
 * grows back on the server, {@link #settle} moves a player who would now overlap blocks into the nearest free spot
 * (vanilla never corrects a growing player box), or, in a gap too narrow for the full box, back to the last grounded
 * spot where the full box fitted during the camouflage; the owner's client also pushes itself out of blocks as
 * vanilla always does.
 * 已变色偷渡客的“窄身体”，两端生效（所有者 2026-12-12：“碰撞体积和受击判定也减少一半”）：{@link StowawaySkills#isCamouflaged}
 * 成立期间，玩家碰撞箱宽度乘以 {@link StowawayRules#CAMOUFLAGE_WIDTH_SCALE}（高度与眼高不变），因此碰撞箱以及所有读取碰撞箱的
 * 受击判定（刀、Wathe 客户端的开枪选人、服务端的直线射击、部位受击箱）与减半的模型一致，偷渡客可以贴紧墙壁。Minecraft 实体
 * 碰撞箱是轴对齐的正方形（X 与 Z 共用一个宽度），无法精确复制模型相对朝向的厚度：随朝向变化的碰撞箱会在玩家转身时转进墙里。
 * 两个轴都减半是稳定的做法；从侧面看，变色的偷渡客是更窄的目标，所有者已接受。血量模式的部位受击箱不读取碰撞箱：它们随身体
 * 转动，因此能精确复制模型，只做前后减半（{@code BodyHitboxes.registerDepthScale}，在 {@link StowawaySkills} 中登记），
 * 两端以及记录的姿态历史均如此。
 * <p>{@code PlayerEntityStowawayBodyMixin} 缩放 {@code getBaseDimensions}；{@link #refresh} 在两端每刻调用
 * （{@link StowawayPlayerComponent}），也在变色改变处立即调用，{@link #isThin} 翻转时重新计算缓存的碰撞箱，因此判定的其他输入
 * （死亡、职业变化、对局结束）同样覆盖。变色本身已同步给所有客户端，无需额外数据包。服务端碰撞箱变回原宽时，{@link #settle}
 * 把此时会与方块重叠的玩家移到最近的空位（原版从不修正变大的玩家碰撞箱）；缝隙窄到容不下完整碰撞箱时，则移回变色期间完整
 * 碰撞箱最后一次能容下的着地位置；本人客户端也会像原版一样把自己推出方块。
 */
public final class StowawayBody {
    private static final double SETTLE_MOVE_EPSILON_SQUARED = 1.0E-8;

    private StowawayBody() {}

    /**
     * Whether {@code player}'s box is the thin one: camouflaged, and on a client only when the server is a confirmed
     * SparkDLC server (as the camouflage skin). / {@code player} 是否使用窄碰撞箱：已变色；在客户端上仅当服务端已确认是
     * SparkDLC 服务端时（与变色皮肤相同）。
     */
    public static boolean isThin(PlayerEntity player) {
        return !SparkDlcServerConnection.isUnconfirmedClientEntity(player) && StowawaySkills.isCamouflaged(player);
    }

    /** The thin box for {@code original}. / {@code original} 对应的窄碰撞箱。 */
    public static EntityDimensions thin(EntityDimensions original) {
        return original.scaled(StowawayRules.CAMOUFLAGE_WIDTH_SCALE, 1.0F);
    }

    /**
     * Both sides: when {@link #isThin} has flipped since the last call for {@code player}, recalculates its cached box
     * (the flag is {@code state}'s, transient); on the server a box that grew back is then settled into free space.
     * Only a flip is acted on, so no other mod's box is ever recalculated here. On the server, while the body is thin
     * (and at the moment it turns thin, when the box is still full), a grounded spot where the full box fits is
     * remembered as {@link #settle}'s fallback.
     * 两端：{@link #isThin} 自上次调用以来对 {@code player} 发生翻转时，重新计算其缓存的碰撞箱（标记存于 {@code state}，不保存）；
     * 在服务端，变回原宽的碰撞箱随后被安置到空闲空间。只处理翻转，因此这里绝不会重新计算其他模组的碰撞箱。在服务端，身体为窄身体
     * 期间（以及刚变窄、碰撞箱仍完整的那一刻），完整碰撞箱能容下的着地位置会被记下，作为 {@link #settle} 的后备位置。
     */
    static void refresh(PlayerEntity player, StowawayPlayerComponent state) {
        boolean thin = isThin(player);
        ServerPlayerEntity server = player instanceof ServerPlayerEntity serverPlayer ? serverPlayer : null;
        if (thin == state.thinBody()) {
            if (thin && server != null) {
                rememberFullBodyFit(server, state, player.getWidth() / StowawayRules.CAMOUFLAGE_WIDTH_SCALE);
            }
            return;
        }
        state.setThinBody(thin);
        float before = player.getWidth();
        // The box is still the full one here. / 此处碰撞箱仍是完整的。
        if (thin && server != null) rememberFullBodyFit(server, state, before);
        player.calculateDimensions();
        if (!thin && server != null) {
            Vec3d fallback = state.takeFullBodyFit(server.getWorld().getRegistryKey());
            if (player.getWidth() > before) settle(server, before, fallback);
        }
    }

    /**
     * Server only: remembers {@code player}'s feet when it stands on the ground and a box {@code fullWidth} wide
     * around its current one meets no block. / 仅服务端：{@code player} 着地、且以其当前碰撞箱为中心、宽 {@code fullWidth}
     * 的碰撞箱不与任何方块相交时，记下其脚部位置。
     */
    private static void rememberFullBodyFit(ServerPlayerEntity player, StowawayPlayerComponent state, float fullWidth) {
        if (!player.isOnGround()) return;
        double grow = Math.max(0.0F, fullWidth - player.getWidth()) / 2.0;
        if (player.getWorld().isBlockSpaceEmpty(player, player.getBoundingBox().expand(grow, 0.0, grow))) {
            state.rememberFullBodyFit(player.getWorld().getRegistryKey(), player.getPos());
        }
    }

    /**
     * Server only, after the box grew from {@code previousWidth}: when the body now overlaps blocks, moves it sideways
     * by at most half the width it grew by to the closest spot that fits (vanilla's own search for a growing entity,
     * {@code findClosestCollision}, as {@code TomatoHeadTransformService.settle}), through {@code requestTeleport} so the
     * owner's client follows. In a gap too narrow for the full box no such spot exists; the body then goes back to
     * {@code fallback}, the last grounded spot where the full box fitted during the camouflage, when it still fits.
     * Nothing when the body is free, spectating, or neither fits (the client's own push-out of blocks then applies).
     * Block collisions only.
     * 仅服务端，在碰撞箱从 {@code previousWidth} 变宽之后：身体此时与方块重叠时，横向至多移动“变宽量的一半”，到最近的容得下的
     * 位置（原版为变大实体所做的搜索 {@code findClosestCollision}，与 {@code TomatoHeadTransformService.settle} 相同），通过
     * {@code requestTeleport} 让本人客户端跟随。缝隙窄到容不下完整碰撞箱时不存在这样的位置；此时若 {@code fallback}（变色期间
     * 完整碰撞箱最后一次能容下的着地位置）仍容得下，就回到那里。身体处于空闲空间、旁观或两者都容不下时什么也不做（此时由客户端
     * 自身把玩家推出方块）。只考虑方块碰撞。
     */
    static void settle(ServerPlayerEntity player, float previousWidth, @Nullable Vec3d fallback) {
        if (player.isSpectator() || !player.isAlive()
                || GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || player.getWorld().isBlockSpaceEmpty(player, player.getBoundingBox())) return;
        EntityDimensions dimensions = player.getDimensions(player.getPose());
        double slack = Math.max(0.0F, dimensions.width() - previousWidth) + 1.0E-6;
        Vec3d centre = player.getPos().add(0.0, dimensions.height() / 2.0, 0.0);
        Optional<Vec3d> free = player.getWorld().findClosestCollision(player,
                VoxelShapes.cuboid(Box.of(centre, slack, 1.0E-6, slack)), centre, dimensions.width(),
                dimensions.height(), dimensions.width());
        Vec3d feet;
        if (free.isPresent()) {
            feet = free.get().add(0.0, -dimensions.height() / 2.0, 0.0);
        } else if (fallback != null && player.getWorld().isBlockSpaceEmpty(player, dimensions.getBoxAt(fallback))) {
            feet = fallback;
        } else {
            return;
        }
        if (feet.squaredDistanceTo(player.getPos()) > SETTLE_MOVE_EPSILON_SQUARED) {
            player.requestTeleport(feet.x, feet.y, feet.z);
        }
    }
}
