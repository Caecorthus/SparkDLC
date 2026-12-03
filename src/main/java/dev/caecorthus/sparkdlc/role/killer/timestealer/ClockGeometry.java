package dev.caecorthus.sparkdlc.role.killer.timestealer;

import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Side-neutral Clock ray geometry, shared by the authoritative server use and the client crosshair so both agree.
 * Who counts as a candidate is the caller's predicate (the server passes the full targeting veto, the client only
 * public state), so this class reads no role, trait or faction data.
 * 两端通用的时钟射线几何，由服务端权威使用与客户端准星共用，使双方判定一致。候选资格由调用方的判定决定
 * （服务端传入完整的目标否决，客户端只传入公开状态），因此本类不读取任何职业、词条或阵营数据。
 */
public final class ClockGeometry {
    /**
     * Line-of-sight sample points sit this far inside the real hitbox, so a point never lies on a face shared with a
     * floor, wall or door (vanilla extends a raycast by 1e-7 past its end and would report that surface as a hit).
     * 视线采样点位于真实命中盒内侧的该距离处，使采样点永远不落在与地板、墙或门共用的面上
     * （原版射线会越过终点 1e-7，会把该表面判为命中）。
     */
    static final double SAMPLE_INSET = 0.1D;
    /** Tolerance for "the block hit is at (or past) the sample point". / “方块命中点位于采样点处（或之后）”的容差。 */
    private static final double LOS_EPSILON = 1.0E-4D;

    private ClockGeometry() {
    }

    /**
     * Frozen contract (mirrors {@code ControlExpertTaserTargeting.findTarget}): the nearest eligible player along
     * {@code user}'s eye ray of length {@code range}, truncated at the first collider block, where eligibility is
     * decided before any geometry so ineligible players are transparent, and the pick uses hitboxes expanded by
     * {@link TimeStealerRules#CLOCK_BOX_EXPANSION} for aim tolerance only. Two hard checks apply to each ray-hit
     * candidate before the nearest pick: the eye-to-real-(unexpanded)-hitbox distance must be at most {@code range},
     * and the line of sight from the eye to the unexpanded hitbox must be unobstructed by collider blocks (a door is
     * thinner than the expansion), so an out-of-range or hidden player never shields a reachable one behind it.
     * A player's hitbox is its vanilla box, or with health mode on its body-part boxes ({@link #playerHitbox}), on
     * both sides, so the server and the crosshair still agree. Callers pass {@link TimeStealerRules#CLOCK_RANGE}.
     * Returns {@code null} when nothing qualifies.
     * 冻结契约（对应 {@code ControlExpertTaserTargeting.findTarget}）：沿 {@code user} 视线、长度为 {@code range}
     * 且在第一个碰撞方块处截断的射线上最近的合格玩家；资格判定先于任何几何计算，因此不合格者是透明的；选取时命中盒
     * 按 {@link TimeStealerRules#CLOCK_BOX_EXPANSION} 扩展，仅用于瞄准容差。选取最近者之前，对每个被射线触及的候选者
     * 施加两道硬校验：眼睛到真实（未扩展）命中盒的距离不超过 {@code range}，且眼睛到未扩展命中盒的视线不被碰撞方块
     * 遮挡（门的厚度小于扩展量），因此超出距离或被遮住的玩家绝不会挡住其后可命中的玩家。玩家的命中盒在两端都是其原版
     * 碰撞箱，健康模式开启时为其身体部位箱体（{@link #playerHitbox}），因此服务端与准星仍然一致。
     * 调用方传入 {@link TimeStealerRules#CLOCK_RANGE}。无人合格时返回 {@code null}。
     */
    public static <T extends PlayerEntity> @Nullable T findTarget(PlayerEntity user, double range,
                                                                  Iterable<? extends T> candidates,
                                                                  Predicate<? super T> eligible) {
        if (user == null || candidates == null || eligible == null || !(range > 0.0D)) {
            return null;
        }
        World world = user.getWorld();
        Vec3d start = user.getEyePos();
        Vec3d end = aimEnd(world, user, start, range);
        return pickBy(start, end, range, candidates, candidate -> candidate != user && eligible.test(candidate),
                ClockGeometry::playerHitbox, (from, to) -> segmentClear(world, from, to, user));
    }

    /**
     * The same Clock ray and pick as {@link #findTarget}, over the world's other entities near the block-cut aim that
     * pass {@code eligible} (the server passes the killable-Partygoer check). Server-side use only.
     * 与 {@link #findTarget} 相同的时钟射线与选取规则，候选者为方块截断后的瞄准线附近、通过 {@code eligible} 的世界中其他实体
     * （服务端传入可击杀派对客判定）。仅供服务端使用。
     */
    public static @Nullable Entity findEntity(PlayerEntity user, double range, Predicate<? super Entity> eligible) {
        if (user == null || eligible == null || !(range > 0.0D)) {
            return null;
        }
        World world = user.getWorld();
        Vec3d start = user.getEyePos();
        Vec3d end = aimEnd(world, user, start, range);
        List<Entity> candidates = world.getOtherEntities(user,
                new Box(start, end).expand(TimeStealerRules.CLOCK_BOX_EXPANSION + 1.0D), eligible);
        return pick(start, end, range, candidates, candidate -> true, Entity::getBoundingBox,
                (from, to) -> segmentClear(world, from, to, user));
    }

    /**
     * End of the aim ray of length {@code range} from {@code start}, cut at the first collider block. On the server
     * vanilla has already applied the use packet's yaw and pitch, so this is the user's real aim.
     * 从 {@code start} 出发、长度为 {@code range} 的瞄准射线终点，在第一个碰撞方块处截断。服务端调用时原版已应用使用物品
     * 数据包中的朝向，因此这就是使用者真实的瞄准方向。
     */
    /**
     * Squared eye distance at which the Clock's aim ray (cut at blocks, boxes grown by
     * {@link TimeStealerRules#CLOCK_BOX_EXPANSION}) enters {@code entity}; infinity when it misses. Used to compare a
     * Partygoer with the picked player on the same terms: a player on its {@link #playerHitbox}, as it was picked.
     * 时钟瞄准射线（在方块处截断，命中盒按 CLOCK_BOX_EXPANSION 扩展）进入 entity 时距眼睛的距离平方；未命中时为无穷大。
     * 用于以同一标准比较派对客与选中的玩家：玩家按其 {@link #playerHitbox} 量取，与选中它时一致。
     */
    public static double aimEntrySquared(PlayerEntity user, Entity entity, double range) {
        Vec3d start = user.getEyePos();
        Vec3d end = aimEnd(user.getWorld(), user, start, range);
        Hitbox hitbox = entity instanceof PlayerEntity player
                ? playerHitbox(player)
                : boxHitbox(entity.getBoundingBox());
        Vec3d hit = hitbox.entry(start, end, TimeStealerRules.CLOCK_BOX_EXPANSION);
        return hit == null ? Double.POSITIVE_INFINITY : start.squaredDistanceTo(hit);
    }

    private static Vec3d aimEnd(World world, PlayerEntity user, Vec3d start, double range) {
        Vec3d end = start.add(user.getRotationVec(1.0F).multiply(range));
        BlockHitResult block = world.raycast(new RaycastContext(
                start, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, user));
        return block.getType() != HitResult.Type.MISS ? block.getPos() : end;
    }

    /**
     * Pure core over the block-truncated segment {@code start..end}: eligibility first, then the expanded-box ray hit,
     * then the two hard checks as a per-candidate filter, and the nearest survivor (by expanded-box entry) wins. The
     * hard checks run only for a candidate nearer than the current best, so sight rays stay rare. A candidate failing
     * a hard check is skipped exactly like an ineligible one: it can neither be stolen from nor shield anyone.
     * {@code segmentClear} answers whether no collider block lies between two points.
     * 在已按方块截断的线段 {@code start..end} 上的纯核心：先判定资格，再做扩展盒射线命中，随后把两道硬校验作为逐个
     * 候选者的过滤条件，最终由（按扩展盒进入距离）最近的幸存者胜出。只对比当前最佳者更近的候选者执行硬校验，使视线射线
     * 保持稀少。未通过硬校验的候选者与不合格者一样被跳过：既不会被窃取，也不会挡住其他人。
     * {@code segmentClear} 回答两点之间是否没有碰撞方块。
     */
    static <T> @Nullable T pick(Vec3d start, Vec3d end, double range, Iterable<? extends T> candidates,
                                Predicate<? super T> eligible, Function<? super T, Box> boxOf,
                                BiPredicate<Vec3d, Vec3d> segmentClear) {
        return pickBy(start, end, range, candidates, eligible, candidate -> boxHitbox(boxOf.apply(candidate)),
                segmentClear);
    }

    /**
     * {@link #pick} over each candidate's {@link Hitbox}, read only for an eligible candidate.
     * 按每个候选者的 {@link Hitbox} 执行的 {@link #pick}，只对合格候选者读取。
     */
    static <T> @Nullable T pickBy(Vec3d start, Vec3d end, double range, Iterable<? extends T> candidates,
                                  Predicate<? super T> eligible, Function<? super T, Hitbox> hitboxOf,
                                  BiPredicate<Vec3d, Vec3d> segmentClear) {
        T selected = null;
        double closest = Double.POSITIVE_INFINITY;
        for (T candidate : candidates) {
            if (!eligible.test(candidate)) {
                continue;
            }
            Hitbox hitbox = hitboxOf.apply(candidate);
            Vec3d hit = hitbox.entry(start, end, TimeStealerRules.CLOCK_BOX_EXPANSION);
            if (hit == null) {
                continue;
            }
            double distance = start.squaredDistanceTo(hit);
            if (distance >= closest
                    || hitbox.squaredDistance(start) > range * range
                    || !hasLineOfSight(start, end, hitbox, segmentClear)) {
                continue;
            }
            closest = distance;
            selected = candidate;
        }
        return selected;
    }

    /**
     * What the Clock tests on one candidate: the real hitbox, which the aim may enter grown by a margin, whose distance
     * is the reach and whose sample points stand for it in the sight check.
     * 时钟对一名候选者检测的对象：真实命中盒，瞄准可按余量扩大后进入它，到它的距离即射程，其采样点在视线检查中代表它。
     */
    interface Hitbox {
        /**
         * Where {@code start → end} enters the hitbox grown by {@code margin}: {@code start} when it lies inside,
         * null on a miss. / {@code start → end} 进入按 {@code margin} 扩大的命中盒处：起点在内时为起点，未命中为 null。
         */
        @Nullable Vec3d entry(Vec3d start, Vec3d end, double margin);

        /** Squared distance from {@code point} to the real hitbox (0 inside). / 点到真实命中盒的距离平方（在内为 0）。 */
        double squaredDistance(Vec3d point);

        /** Points whose sight from the eye proves sight of the hitbox. / 从眼睛看到即可证明命中盒可见的采样点。 */
        List<Vec3d> samplePoints();
    }

    /** A single box as the hitbox (every non-player entity). / 以单个箱体为命中盒（所有非玩家实体）。 */
    static Hitbox boxHitbox(Box box) {
        return new Hitbox() {
            @Override
            public @Nullable Vec3d entry(Vec3d start, Vec3d end, double margin) {
                Box aimBox = box.expand(margin);
                return aimBox.contains(start) ? start : aimBox.raycast(start, end).orElse(null);
            }

            @Override
            public double squaredDistance(Vec3d point) {
                return squaredDistanceToBox(point, box);
            }

            @Override
            public List<Vec3d> samplePoints() {
                return ClockGeometry.samplePoints(box);
            }
        };
    }

    /**
     * A player's hitbox through {@link PlayerHitVolumes}: with health mode off exactly its vanilla box
     * ({@link #boxHitbox}); with it on its nine body-part boxes, entered exactly as the drawn body lies (an arm out of
     * the vanilla box, a crouching, crawling or sleeping body), reach measured to the nearest part, and the centre of
     * each part as the sight samples (nine at most, so the per-frame crosshair stays cheap).
     * 经 {@link PlayerHitVolumes} 得到的玩家命中盒：健康模式关闭时恰为其原版碰撞箱（{@link #boxHitbox}）；开启时为其九个身体
     * 部位箱体，按绘制出的身体精确检测进入（伸出原版碰撞箱的手臂、潜行、爬行或睡觉的身体），射程量到最近的部位，视线采样取
     * 每个部位的中心（至多九个，使逐帧的准星保持低开销）。
     */
    static Hitbox playerHitbox(PlayerEntity player) {
        if (!PlayerHitVolumes.usesBodyParts(player.getWorld())) {
            return boxHitbox(player.getBoundingBox());
        }
        return new Hitbox() {
            @Override
            public @Nullable Vec3d entry(Vec3d start, Vec3d end, double margin) {
                return PlayerHitVolumes.contains(player, start, margin)
                        ? start
                        : PlayerHitVolumes.raycast(player, start, end, margin).orElse(null);
            }

            @Override
            public double squaredDistance(Vec3d point) {
                double nearest = Double.POSITIVE_INFINITY;
                for (Box part : PlayerHitVolumes.current(player)) {
                    nearest = Math.min(nearest, squaredDistanceToBox(point, part));
                }
                return nearest;
            }

            @Override
            public List<Vec3d> samplePoints() {
                List<Box> parts = PlayerHitVolumes.current(player);
                List<Vec3d> points = new ArrayList<>(parts.size());
                for (Box part : parts) {
                    points.add(part.getCenter());
                }
                return points;
            }
        };
    }

    /** Squared distance from {@code point} to the closest point of {@code box} (0 inside). / 点到盒最近点距离的平方（在盒内为 0）。 */
    static double squaredDistanceToBox(Vec3d point, Box box) {
        double dx = Math.max(Math.max(box.minX - point.x, 0.0D), point.x - box.maxX);
        double dy = Math.max(Math.max(box.minY - point.y, 0.0D), point.y - box.maxY);
        double dz = Math.max(Math.max(box.minZ - point.z, 0.0D), point.z - box.maxZ);
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * Whether any part of the real {@code box} is visible from {@code start}. The aim segment already stops at the
     * first collider block, so an aim ray that reaches the real box proves sight on its own; otherwise at least one
     * inset sample point must be reachable through collider shapes. A player flush behind a closed door is picked only
     * through the 0.2 expansion, and every sample point lies behind the door, so it is rejected.
     * 真实的 {@code box} 是否有任一部分能从 {@code start} 看到。瞄准线段已在第一个碰撞方块处截止，因此瞄准射线本身
     * 触及真实命中盒即足以证明可见；否则至少要有一个内缩采样点能穿过碰撞形状到达。紧贴关着的门背后的玩家只会经 0.2
     * 扩展被选中，而其所有采样点都在门后，因此会被拒绝。
     */
    static boolean hasLineOfSight(Vec3d start, Vec3d end, Box box, BiPredicate<Vec3d, Vec3d> segmentClear) {
        return hasLineOfSight(start, end, boxHitbox(box), segmentClear);
    }

    /** {@link #hasLineOfSight(Vec3d, Vec3d, Box, BiPredicate)} on a {@link Hitbox}. / 对 {@link Hitbox} 的视线判定。 */
    static boolean hasLineOfSight(Vec3d start, Vec3d end, Hitbox hitbox, BiPredicate<Vec3d, Vec3d> segmentClear) {
        if (hitbox.entry(start, end, 0.0D) != null) {
            return true;
        }
        for (Vec3d point : hitbox.samplePoints()) {
            if (segmentClear.test(start, point)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Centre column and the four inset corners, each at the upper-body and mid-body height of the real box.
     * 真实命中盒的中轴与四个内缩角，各取上身与中部两个高度。
     */
    static List<Vec3d> samplePoints(Box box) {
        double inset = Math.min(SAMPLE_INSET,
                Math.min(box.getLengthX(), Math.min(box.getLengthY(), box.getLengthZ())) / 2.0D);
        double minX = box.minX + inset;
        double maxX = box.maxX - inset;
        double minZ = box.minZ + inset;
        double maxZ = box.maxZ - inset;
        Vec3d center = box.getCenter();
        double top = box.maxY - inset;
        double mid = center.y;
        return List.of(
                new Vec3d(center.x, top, center.z),
                new Vec3d(minX, top, minZ),
                new Vec3d(maxX, top, minZ),
                new Vec3d(minX, top, maxZ),
                new Vec3d(maxX, top, maxZ),
                center,
                new Vec3d(minX, mid, minZ),
                new Vec3d(maxX, mid, minZ),
                new Vec3d(minX, mid, maxZ),
                new Vec3d(maxX, mid, maxZ));
    }

    /** No collider block between {@code from} and {@code to}. / 两点之间没有碰撞方块。 */
    private static boolean segmentClear(World world, Vec3d from, Vec3d to, Entity context) {
        double length = from.squaredDistanceTo(to);
        if (length < LOS_EPSILON * LOS_EPSILON) {
            return true;
        }
        BlockHitResult hit = world.raycast(new RaycastContext(
                from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, context));
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        double blocked = Math.sqrt(from.squaredDistanceTo(hit.getPos()));
        return blocked >= Math.sqrt(length) - LOS_EPSILON;
    }
}
