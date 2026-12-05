package dev.caecorthus.sparkdlc.health.hitbox;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Vanilla's two entity ray picks of {@code ProjectileUtil} as they run with health mode on: line for line the vanilla
 * loops of {@code ProjectileUtil.raycast} (the crosshair, so melee and every use on an entity) and
 * {@code ProjectileUtil.getEntityCollision} (Wathe's guns and knife, every {@code getCollision} pick, arrows and other
 * vanilla projectiles), except that a player is tested against its part boxes ({@link PlayerHitVolumes#raycast},
 * {@link PlayerHitVolumes#contains}) instead of its vanilla box. Every other entity keeps its vanilla box, margin and
 * tie rules. Called only by {@code mixin.health.ProjectileUtilBodyPartPickMixin}, and only with health mode on.
 *
 * <p>The part boxes reach past the vanilla box (an arm of a turned body, a crawling or sleeping one), which a caller's
 * search box, built around the vanilla boxes, does not foresee; the entity lookup is therefore widened by
 * {@link #BODY_REACH} and each player kept only when its whole body ({@link PlayerHitVolumes#envelope}) meets the
 * caller's box, each other entity only when its own box does, which is the lookup vanilla made.</p>
 *
 * 健康模式开启时原版 {@code ProjectileUtil} 的两种实体射线选取：逐行照搬原版 {@code ProjectileUtil.raycast}（准星，因而包括近战
 * 与一切对实体的使用）与 {@code ProjectileUtil.getEntityCollision}（Wathe 的枪与刀、一切 {@code getCollision} 选取、箭与其他原版
 * 投射物）的循环，唯一区别是玩家按其部位箱体检测（{@link PlayerHitVolumes#raycast}、{@link PlayerHitVolumes#contains}），而不是
 * 原版碰撞箱。其他实体保持其原版碰撞箱、余量与平局规则。只由 {@code mixin.health.ProjectileUtilBodyPartPickMixin} 调用，且只在
 * 健康模式开启时调用。
 *
 * <p>部位箱体会伸出原版碰撞箱（转身时的手臂、爬行或睡觉的身体），而调用方围绕原版碰撞箱构建的搜索箱体并未考虑到这一点；因此
 * 实体查找扩大 {@link #BODY_REACH}，玩家只有在其整个身体（{@link PlayerHitVolumes#envelope}）与调用方箱体相交时才保留，其他实体
 * 只有在其自身碰撞箱相交时才保留，这正是原版所做的查找。</p>
 */
public final class BodyPartRayPicks {
    /**
     * How far the part boxes of a player can reach past its vanilla box: a sleeping body lies about 1.4 blocks beyond
     * its 0.2-block box; 2 covers that up to a scale of about 1.4.
     * 玩家部位箱体可伸出其原版碰撞箱的距离：睡觉的身体约躺出其 0.2 格碰撞箱 1.4 格；2 可覆盖到约 1.4 倍缩放。
     */
    static final double BODY_REACH = 2.0;

    private BodyPartRayPicks() {
    }

    /**
     * {@code ProjectileUtil.raycast} with players hit through their part boxes. {@code maxDistance} is squared, as in
     * vanilla. / 玩家按部位箱体命中的 {@code ProjectileUtil.raycast}。{@code maxDistance} 与原版一样为平方值。
     */
    public static @Nullable EntityHitResult raycast(Entity entity, Vec3d min, Vec3d max, Box box,
                                                    Predicate<Entity> predicate, double maxDistance) {
        World world = entity.getWorld();
        double nearest = maxDistance;
        Entity picked = null;
        Vec3d pickedPoint = null;
        for (Entity candidate : candidates(world, entity, box, predicate)) {
            double margin = candidate.getTargetingMargin();
            Optional<Vec3d> entry;
            boolean inside;
            if (candidate instanceof PlayerEntity player) {
                entry = PlayerHitVolumes.raycast(player, min, max, margin);
                inside = PlayerHitVolumes.contains(player, min, margin);
            } else {
                Box grown = candidate.getBoundingBox().expand(margin);
                entry = grown.raycast(min, max);
                inside = grown.contains(min);
            }
            if (inside) {
                if (nearest >= 0.0) {
                    picked = candidate;
                    pickedPoint = entry.orElse(min);
                    nearest = 0.0;
                }
            } else if (entry.isPresent()) {
                Vec3d point = entry.get();
                double squared = min.squaredDistanceTo(point);
                if (squared < nearest || nearest == 0.0) {
                    if (candidate.getRootVehicle() == entity.getRootVehicle()) {
                        if (nearest == 0.0) {
                            picked = candidate;
                            pickedPoint = point;
                        }
                    } else {
                        picked = candidate;
                        pickedPoint = point;
                        nearest = squared;
                    }
                }
            }
        }
        return picked == null ? null : new EntityHitResult(picked, pickedPoint);
    }

    /**
     * {@code ProjectileUtil.getEntityCollision} with players hit through their part boxes, grown by {@code margin}
     * as vanilla grows every box. / 玩家按部位箱体命中的 {@code ProjectileUtil.getEntityCollision}，部位箱体按
     * {@code margin} 扩大，与原版扩大每个箱体一致。
     */
    public static @Nullable EntityHitResult entityCollision(World world, Entity entity, Vec3d min, Vec3d max, Box box,
                                                            Predicate<Entity> predicate, float margin) {
        double nearest = Double.MAX_VALUE;
        Entity picked = null;
        for (Entity candidate : candidates(world, entity, box, predicate)) {
            Optional<Vec3d> entry = candidate instanceof PlayerEntity player
                    ? PlayerHitVolumes.raycast(player, min, max, margin)
                    : candidate.getBoundingBox().expand(margin).raycast(min, max);
            if (entry.isPresent()) {
                double squared = min.squaredDistanceTo(entry.get());
                if (squared < nearest) {
                    picked = candidate;
                    nearest = squared;
                }
            }
        }
        return picked == null ? null : new EntityHitResult(picked);
    }

    /**
     * The entities vanilla's lookup in {@code box} finds, plus the players whose drawn body meets {@code box} while
     * their vanilla box does not. / 原版在 {@code box} 内查找到的实体，外加原版碰撞箱不与 {@code box} 相交、但绘制出的身体与之
     * 相交的玩家。
     */
    private static List<Entity> candidates(World world, Entity entity, Box box, Predicate<Entity> predicate) {
        List<Entity> candidates = new ArrayList<>();
        for (Entity candidate : world.getOtherEntities(entity, box.expand(BODY_REACH), predicate)) {
            Box reach = candidate instanceof PlayerEntity player
                    ? PlayerHitVolumes.envelope(player)
                    : candidate.getBoundingBox();
            if (reach.intersects(box)) {
                candidates.add(candidate);
            }
        }
        return candidates;
    }
}
