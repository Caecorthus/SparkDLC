package dev.caecorthus.sparkdlc.role.killer.magician;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * A puppet is as big as the player it copies (owner decision D6, forum T-0013, 2026-10-25). The only body-size rule
 * today is the Childish trait: a {@code generic.scale} modifier ({@code sparkdlc:childish_scale}, -0.25
 * multiplied total, so 0.75) that vanilla applies to the model, shadow, hitbox and eye height. The server copies it onto
 * the puppet once at spawn, so every viewer (copied player loaded or not) and every puppet hit get that size through
 * vanilla's tracked-attribute sync; no packet, tracked data or NBT is added.
 * <ul>
 *     <li>copied player online, playing and alive: their live modifier, verbatim (no modifier, no shrink);</li>
 *     <li>otherwise (dead, spectating, offline): the round-end traits through the trait API (the death
 *     snapshot, else the assignment snapshot), so a dead Childish player's puppet stays small and the size never
 *     reveals a death (D7).</li>
 * </ul>
 * When the round-end traits do not list Childish the puppet keeps the normal size.
 * 皮套与被复制玩家一样大（所有者决定 D6，论坛 T-0013，2026-10-25）。目前唯一的体型规则是幼稚词条：一个
 * {@code generic.scale} 修饰符（{@code sparkdlc:childish_scale}，-0.25 乘算总值，即 0.75），原版会把它应用到模型、阴影、
 * 碰撞箱与视线高度。服务端在生成时把它复制到皮套上一次，因此所有观察者（无论是否加载了被复制玩家）和所有皮套命中判定都经由
 * 原版的追踪属性同步得到该体型；不新增数据包、追踪数据或 NBT。被复制玩家在线、参与且存活时：原样复制其实时修饰符（没有则
 * 不缩小）；否则（已死亡、旁观、离线）：经词条 API 读取本局最终词条（死亡快照，否则为分配快照），使已死亡幼稚
 * 玩家的皮套仍然偏小，体型永不暴露死亡（D7）。本局最终词条不含幼稚时皮套保持正常体型。
 */
public final class MagicianPuppetBodySize {
    static final Identifier CHILDISH_TRAIT = Identifier.of("sparkdlc", "childish");
    static final Identifier CHILDISH_SCALE = Identifier.of("sparkdlc", "childish_scale");
    // The Childish trait's own modifier (GlobalTraitService), which the trait API does not expose; used only when the
    // copied player no longer carries it. / 幼稚词条自身的修饰符（GlobalTraitService），词条 API 未公开；仅在被复制
    // 玩家身上已不再带有该修饰符时使用。
    static final EntityAttributeModifier CHILDISH_SNAPSHOT_SCALE = new EntityAttributeModifier(CHILDISH_SCALE, -0.25,
            EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    /**
     * A player's body for each pose (vanilla 1.21.1 {@code PlayerEntity.POSE_DIMENSIONS}, which is private; standing is
     * the public {@link PlayerEntity#STANDING_DIMENSIONS}), before scale. The puppet replays the copied player's pose, so
     * a crouching, crawling or swimming puppet has that player's box and eye height instead of the entity type's fixed
     * 0.6 x 1.8 (forum T-0051). The vehicle attachment is left out: a puppet never rides.
     * 玩家每个姿态的身体尺寸（原版 1.21.1 私有的 {@code PlayerEntity.POSE_DIMENSIONS}；站立取公开的
     * {@link PlayerEntity#STANDING_DIMENSIONS}），未乘体型缩放。皮套回放被复制玩家的姿态，因此潜行、爬行或游泳的皮套使用
     * 该玩家的碰撞箱与视线高度，而非实体类型固定的 0.6 x 1.8（论坛 T-0051）。不含载具挂点：皮套从不骑乘。
     */
    private static final class PlayerPoses {
        static final Map<EntityPose, EntityDimensions> TABLE = playerPoses();
    }

    private MagicianPuppetBodySize() {
    }

    /**
     * The copied player's unscaled body in {@code pose}, as {@code PlayerEntity#getBaseDimensions} gives it (sleeping is
     * already handled by {@code LivingEntity#getDimensions}). The Childish {@code generic.scale} copied by
     * {@link #copyOnto} still applies on top, through vanilla. A Pig player's pig box is not copied: the puppet always
     * looks like a human (see {@code MagicianPuppetAppearance}), and its box follows that look.
     * 被复制玩家在 {@code pose} 下未缩放的身体尺寸，与 {@code PlayerEntity#getBaseDimensions} 一致（睡姿已由
     * {@code LivingEntity#getDimensions} 处理）。{@link #copyOnto} 复制的幼稚 {@code generic.scale} 仍经由原版叠加其上。
     * 不复制猪玩家的猪碰撞箱：皮套始终呈人形（见 {@code MagicianPuppetAppearance}），碰撞箱跟随其外观。
     */
    static EntityDimensions playerDimensions(EntityPose pose) {
        return PlayerPoses.TABLE.getOrDefault(pose, PlayerEntity.STANDING_DIMENSIONS);
    }

    private static Map<EntityPose, EntityDimensions> playerPoses() {
        Map<EntityPose, EntityDimensions> poses = new EnumMap<>(EntityPose.class);
        EntityDimensions lying = EntityDimensions.changing(0.6F, 0.6F).withEyeHeight(0.4F);
        poses.put(EntityPose.STANDING, PlayerEntity.STANDING_DIMENSIONS);
        // LivingEntity.SLEEPING_DIMENSIONS (protected); LivingEntity#getDimensions answers sleeping before asking us.
        // 即 LivingEntity.SLEEPING_DIMENSIONS（protected）；LivingEntity#getDimensions 在询问本表之前已处理睡姿。
        poses.put(EntityPose.SLEEPING, EntityDimensions.fixed(0.2F, 0.2F).withEyeHeight(0.2F));
        poses.put(EntityPose.FALL_FLYING, lying);
        poses.put(EntityPose.SWIMMING, lying);
        poses.put(EntityPose.SPIN_ATTACK, lying);
        poses.put(EntityPose.CROUCHING, EntityDimensions.changing(0.6F, 1.5F).withEyeHeight(1.27F));
        poses.put(EntityPose.DYING, EntityDimensions.fixed(0.2F, 0.2F).withEyeHeight(1.62F));
        return Map.copyOf(poses);
    }

    /** Length, width and height of a lying body, and how far its centre is behind the pillow point. / 躺卧身体的长、宽、高，以及其中心在枕头点之后的距离。 */
    static final double LYING_LENGTH = 2.0, LYING_WIDTH = 0.6, LYING_HEIGHT = 0.4, LYING_CENTRE_BACK = 0.8;

    /**
     * The box of a lying puppet (a held body in the sleeping pose), ported from StarRailExpress's lying body: the
     * puppet's position is the pillow point, {@code headward} the direction from its feet to its head, and the body is
     * a 2.0 x 0.6 x 0.4 box whose centre is 0.8 behind the position, so it reaches from 0.2 ahead of the pillow point
     * to 1.8 behind it; all times the body scale.
     * 躺卧皮套（睡姿的被持有身体）的碰撞箱，移植自 StarRailExpress 的躺卧身体：皮套位置为枕头点，{@code headward} 为脚指向头的
     * 方向，身体是 2.0 x 0.6 x 0.4 的箱体，其中心在位置之后 0.8 处，因此从枕头点前方 0.2 延伸到后方 1.8；均乘以体型缩放。
     */
    public static Box lyingBox(Vec3d pos, Direction headward, float scale) {
        double x = pos.x - headward.getOffsetX() * LYING_CENTRE_BACK * scale;
        double z = pos.z - headward.getOffsetZ() * LYING_CENTRE_BACK * scale;
        double halfLength = LYING_LENGTH / 2.0 * scale, halfWidth = LYING_WIDTH / 2.0 * scale;
        double halfX = headward.getAxis() == Direction.Axis.X ? halfLength : halfWidth;
        double halfZ = headward.getAxis() == Direction.Axis.Z ? halfLength : halfWidth;
        return new Box(x - halfX, pos.y, z - halfZ, x + halfX, pos.y + LYING_HEIGHT * scale, z + halfZ);
    }

    /** Server only, before the puppet spawns. / 仅服务端，在皮套生成之前调用。 */
    public static void copyOnto(MagicianPlaybackEntity puppet, ServerWorld world, @Nullable UUID copied) {
        EntityAttributeInstance scale = puppet.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if (scale == null || copied == null) {
            return;
        }
        EntityAttributeModifier childish = childishScale(world, copied);
        if (childish != null && !scale.hasModifier(childish.id())) {
            scale.addTemporaryModifier(childish);
            puppet.calculateDimensions();
        }
    }

    private static @Nullable EntityAttributeModifier childishScale(ServerWorld world, UUID copied) {
        ServerPlayerEntity live = world.getServer().getPlayerManager().getPlayer(copied);
        if (live != null && GameFunctions.isPlayerPlayingAndAlive(live)) {
            EntityAttributeInstance liveScale = live.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
            return choose(true, liveScale == null ? null : liveScale.getModifier(CHILDISH_SCALE), null);
        }
        return choose(false, null, SparkTraitsApi.getRoundEndTraitIds(world, copied));
    }

    /**
     * The modifier a puppet takes: a playing, alive copied player's live one; else the snapshot one when the
     * round-end traits list Childish. / 皮套采用的修饰符：参与且存活的被复制玩家用其实时修饰符；否则仅当本局
     * 最终词条含幼稚时使用快照修饰符。
     */
    static @Nullable EntityAttributeModifier choose(boolean playingAlive, @Nullable EntityAttributeModifier live,
                                                    @Nullable Object roundEndTraits) {
        if (playingAlive) {
            return live;
        }
        return roundEndTraits instanceof Collection<?> traits && traits.contains(CHILDISH_TRAIT)
                ? CHILDISH_SNAPSHOT_SCALE
                : null;
    }
}
