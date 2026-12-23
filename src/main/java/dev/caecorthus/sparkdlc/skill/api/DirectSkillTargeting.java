package dev.caecorthus.sparkdlc.skill.api;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Shared check for selecting an individual player with a role skill. Ordinary hits and area effects use their own
 * actions. {@link #allows} asks only the selection vetoes registered here, never the
 * whole player-affect policy list: a caller that never asked those policies (the Guardian Angel, whose caster is an
 * active Wraith that the Wraith isolation refuses everywhere; the Medium, the Magician, the Reporter) keeps its old
 * answer for every other target. {@link #canAffect} is the caller's own {@code canAffectPlayer} check plus the same
 * vetoes; it does not re-classify the action, so a kill or death reason that shares the id is left alone.
 * 主动选择单个玩家为职业技能目标时使用的通用检查。普通攻击和范围效果沿用各自的行为 ID。{@link #allows} 只询问在此登记的
 * 选择否决，从不询问整张玩家影响策略表：原本不询问这些策略的调用方（守护天使，其施法者是激活的冤魂，
 * 冤魂隔离会处处拒绝它；通灵者、魔术师、记者）对其他目标的答复保持不变。{@link #canAffect} 是调用方原有的
 * {@code canAffectPlayer} 检查加上同样的否决；它不会重新归类行为 ID，因此共用该 ID 的击杀或死因不受影响。
 */
public final class DirectSkillTargeting {
    /** A guess or judgment concerns identity, not physical contact. / 猜测与审判针对身份，无需接触实体。 */
    public enum Selection { DIRECT, VERDICT }

    @FunctionalInterface
    public interface SelectionVeto {
        boolean refuses(PlayerEntity caster, PlayerEntity target, Selection selection);
    }

    private static final List<SelectionVeto> VETOES = new CopyOnWriteArrayList<>();

    private DirectSkillTargeting() {}

    /**
     * Registers, at mod initialization, a rule {@code (caster, target) -> true} that keeps {@code target} out of every
     * individual skill selection by another player. It runs on both sides (client HUDs and screens ask it too), so it
     * may read only state synced to every client.
     * 在模组初始化时登记一条规则 {@code (施法者, 目标) -> true}：其他玩家的任何单体技能都不能选中该目标。它在两端都会执行
     * （客户端 HUD 与界面也会询问），因此只能读取同步给所有客户端的状态。
     */
    public static void registerSelectionVeto(BiPredicate<PlayerEntity, PlayerEntity> refuses) {
        Objects.requireNonNull(refuses, "refuses");
        registerSelectionVeto((caster, target, selection) -> refuses.test(caster, target));
    }

    /** A veto may distinguish the action. All other vetoes still run. / 可按动作区分否决规则，不绕过其他限制。 */
    public static void registerSelectionVeto(SelectionVeto refuses) {
        VETOES.add(Objects.requireNonNull(refuses, "refuses"));
    }

    /**
     * Both sides: nearest crosshair hit in blocks, later player in roster order wins ties. Only the caller's filter
     * skips candidates. Include sight or selection vetoes there only if the ray should reach the player behind them.
     * 两端通用：按格数选准星射线最近的命中，同距取玩家列表中靠后者。仅调用方的过滤条件会跳过候选人；
     * 只有在允许改选身后玩家时，才把视线或选择否决放进过滤条件。
     */
    public static @Nullable PlayerEntity nearestOnRay(PlayerEntity caster, double range,
            BiPredicate<PlayerEntity, PlayerEntity> eligible) {
        Vec3d start = caster.getEyePos();
        Vec3d end = start.add(caster.getRotationVec(1.0F).multiply(range));
        PlayerEntity nearest = null;
        double nearestSquared = range * range;
        // Only players are candidates, so this is O(roster) rather than scanning every entity in range.
        // 候选只有玩家，因此复杂度是玩家数，而不是扫描射程内的所有实体。
        for (PlayerEntity target : caster.getWorld().getPlayers()) {
            if (!eligible.test(caster, target)) {
                continue;
            }
            // The crosshair's volumes: the vanilla box, or with health mode on the body-part boxes (PlayerHitVolumes).
            // 准星所用的体积：原版碰撞箱，健康模式开启时为身体部位箱体（PlayerHitVolumes）。
            Optional<Vec3d> hit = PlayerHitVolumes.raycast(target, start, end, target.getTargetingMargin());
            if (hit.isEmpty()) {
                continue;
            }
            double hitSquared = hit.get().squaredDistanceTo(start);
            if (hitSquared <= nearestSquared) {
                nearestSquared = hitSquared;
                nearest = target;
            }
        }
        return nearest;
    }

    public static boolean allows(PlayerEntity caster, PlayerEntity target) {
        return allows(caster, target, Selection.DIRECT);
    }

    public static boolean allows(PlayerEntity caster, PlayerEntity target, Selection selection) {
        if (caster == null || target == null || caster == target) return true;
        for (SelectionVeto veto : VETOES) {
            if (veto.refuses(caster, target, selection)) return false;
        }
        return true;
    }

    public static boolean allows(ServerPlayerEntity caster, UUID targetId) {
        return allows(caster, targetId, Selection.DIRECT);
    }

    public static boolean allows(ServerPlayerEntity caster, UUID targetId, Selection selection) {
        if (targetId == null) return true;
        PlayerEntity target = caster.getWorld().getPlayerByUuid(targetId);
        return target == null || allows(caster, target, selection);
    }

    public static boolean canAffect(PlayerEntity caster, PlayerEntity target, Identifier action, GameWorldComponent game) {
        return allows(caster, target) && SparkFactionApi.canAffectPlayer(caster, target, action, game);
    }
}
