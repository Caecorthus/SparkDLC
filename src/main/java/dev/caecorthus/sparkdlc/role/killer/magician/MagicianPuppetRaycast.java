package dev.caecorthus.sparkdlc.role.killer.magician;

import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.role.WeaponRay;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceRaycast;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Nearest-wins geometry for Magician puppets, the puppet counterpart of the Seeker's {@code SeekerDeviceRaycast}. A
 * puppet is measured like the player it copies (the box growth the weapon gives players; the puppet on its own box,
 * a player with health mode on on its body-part boxes), rays stop at the first COLLIDER block, and only a STRICTLY
 * nearer puppet takes a hit (a tie goes to the real player or device). The server helpers also see Seeker devices the
 * attacker may break, so a puppet never steals a hit a nearer device would absorb and never ends behind one; the
 * caller then skips the Seeker hook whenever a puppet took the hit.
 * 魔术师皮套的“最近者命中”几何，对应搜寻者的 {@code SeekerDeviceRaycast}。皮套与其复制的玩家按相同的方式量取（武器给
 * 玩家的箱体扩大量；皮套按其自身碰撞箱，健康模式开启时玩家按其身体部位箱体），射线止于第一个 COLLIDER 方块，只有严格
 * 更近的皮套才承受命中（距离相同时归真实玩家或设备）。服务端辅助方法同时考虑攻击者可打坏的搜寻者设备，因此皮套既不会
 * 抢走更近设备本应吸收的命中，也不会在设备之后被结束；皮套承受命中时由调用方跳过搜寻者钩子。
 */
final class MagicianPuppetRaycast {
    private MagicianPuppetRaycast() {
    }

    /** A puppet on a segment: entry point and squared distance from the start. / 线段上的皮套：入射点与到起点的平方距离。 */
    record PuppetHit(MagicianPlaybackEntity puppet, Vec3d point, double distanceSquared) {
    }

    static @Nullable MagicianPlaybackEntity beforePlayerAndDevice(ServerPlayerEntity shooter,
                                                                  @Nullable PlayerEntity target, Vec3d start,
                                                                  Vec3d end, double growth) {
        double beat = Math.min(playerDistanceSquared(start, end, target, growth),
                SeekerDeviceRaycast.breakableDeviceSquared(shooter, start, end));
        PuppetHit hit = nearestHittable(shooter, start, end, growth, beat);
        return hit == null ? null : hit.puppet();
    }

    /**
     * The nearest live puppet {@code attacker} may hit ({@link MagicianPuppetHits#hittableBy}) whose box, grown by
     * {@code growth}, meets {@code start → end} (already block-clipped) strictly nearer than {@code beatSquared}.
     * {@code attacker} 可命中的最近活皮套：其按 {@code growth} 扩大后的箱体与（已按方块截断的）线段相交，且严格近于
     * {@code beatSquared}。
     */
    @Nullable
    static PuppetHit nearestHittable(ServerPlayerEntity attacker, Vec3d start, Vec3d end, double growth,
                                     double beatSquared) {
        if (!(attacker.getWorld() instanceof ServerWorld world)) {
            return null;
        }
        List<MagicianPlaybackEntity> candidates = MagicianPlaybackManager.livePuppets(world);
        candidates.removeIf(puppet -> !MagicianPuppetHits.hittableBy(attacker, puppet));
        return nearest(start, end, candidates, growth, beatSquared);
    }

    /**
     * The nearest puppet among {@code candidates} by {@code WeaponRay.nearest}, with its entry point and squared distance; boxes
     * grow by {@code growth}. / 按 {@code WeaponRay.nearest} 选出的最近皮套，附入射点与平方距离；箱体按 {@code growth} 扩大。
     */
    @Nullable
    static PuppetHit nearest(Vec3d start, Vec3d end, Iterable<MagicianPlaybackEntity> candidates, double growth,
                             double beatSquared) {
        double grow = Math.max(0.0, growth);
        return new WeaponRay(start, end, beatSquared).nearest(candidates,
                puppet -> puppet.getBoundingBox().expand(grow), PuppetHit::new);
    }

    /**
     * Squared distance to a player target on the ray: where it enters the target's current hit volumes grown by
     * {@code growth} ({@link PlayerHitVolumes}: the vanilla box, or with health mode on the body-part boxes the
     * weapon's own player pick tests), else their closest point (a lag-compensated pick may miss the current
     * volumes); positive infinity without a target. A puppet keeps its own box: it is an entity, not a player.
     * 射线上到玩家目标的平方距离：进入其按 {@code growth} 扩大的当前命中体积处（{@link PlayerHitVolumes}：原版碰撞箱；健康模式
     * 开启时为武器自身玩家选取所检测的身体部位箱体），否则取其最近点（延迟补偿的选择可能不与当前体积相交）；没有目标时为
     * 正无穷。皮套仍按其自身碰撞箱：它是实体，不是玩家。
     */
    static double playerDistanceSquared(Vec3d start, Vec3d end, @Nullable PlayerEntity target, double growth) {
        if (target == null) {
            return Double.POSITIVE_INFINITY;
        }
        return WeaponRay.playerDistanceSquared(start, end, target, Math.max(0.0, growth));
    }

    /** Pure nearest-wins comparison: a puppet must be strictly nearer. / 纯“最近者命中”比较：皮套必须严格更近。 */
    static boolean puppetWins(double puppetSquared, double beatSquared) {
        return puppetSquared < beatSquared;
    }
}
