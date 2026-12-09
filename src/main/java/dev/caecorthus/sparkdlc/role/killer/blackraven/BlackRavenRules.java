package dev.caecorthus.sparkdlc.role.killer.blackraven;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import java.util.UUID;
import net.minecraft.util.Identifier;

/**
 * Stable gameplay values and pure gates owned by Black Raven.
 * 黑羽鸦拥有的稳定玩法数值与纯规则判断。
 */
public final class BlackRavenRules {
    public static final Identifier ROLE_ID = SparkDLC.id("black_raven");
    public static final Identifier PERCEPTION_SKILL_ID = SparkDLC.id("perception");
    public static final int COLOR = 0x72546C;
    public static final double FEATHER_REACH = 3.0D;
    public static final int MARK_DURATION_TICKS = 20 * 20;
    public static final int FEATHER_COOLDOWN_TICKS = 60 * 20;
    /** Owner 2026-10-21: Perception is usable from round start. / 所有者 2026-10-21：感知开局即可用。 */
    public static final int PERCEPTION_INITIAL_COOLDOWN_TICKS = 0;
    public static final int PERCEPTION_ACTIVE_TICKS = 15 * 20;
    public static final int PERCEPTION_COOLDOWN_TICKS = 90 * 20;
    public static final double PERCEPTION_RADIUS_SQUARED = 8.0D * 8.0D;
    /**
     * Held-instinct x-ray on perceived players (owner 2026-10-21): one raven colour, the ledger's feather-violet
     * {@code SHEEN}, measured from the camera entity. Never a role colour.
     * 按住本能键时对已感知玩家的透视（所有者 2026-10-21）：统一的鸦羽色（感知册的羽毛紫 {@code SHEEN}），以镜头实体为中心
     * 测距。绝不使用职业色。
     */
    public static final int XRAY_COLOR = 0x9D8BC2;
    public static final double XRAY_RADIUS_SQUARED = 8.0D * 8.0D;
    public static final int PERCEPTION_POINT_TICKS = 20;
    public static final int PERCEPTION_REVEAL_POINTS = 10;

    private BlackRavenRules() {
    }

    public static boolean isBlackRaven(Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * Whether a Feather Blade's right click marks its target. The marker's role is not asked (owner 2026-12-01, an
     * item is never bound to a role): any living holder marks, and the mark settles for that holder as it does for a
     * Black Raven ({@code BlackRavenMarkRuntime}).
     * 羽刃的右键是否标记目标。不询问标记者的职业（所有者 2026-12-01，物品永远不绑定角色）：任何存活的持有者都能标记，标记对该
     * 持有者的结算方式与对黑羽鸦相同（{@code BlackRavenMarkRuntime}）。
     */
    public static boolean canMark(
            boolean markerAlive,
            boolean targetAlive,
            boolean self,
            boolean alreadyMarked,
            boolean visible,
            double squaredDistance
    ) {
        return markerAlive
                && targetAlive
                && !self
                && !alreadyMarked
                && visible
                && squaredDistance <= FEATHER_REACH * FEATHER_REACH;
    }

    public static boolean isWithinPerceptionRadius(double squaredDistance) {
        return squaredDistance <= PERCEPTION_RADIUS_SQUARED;
    }

    /** Inclusive 3D camera-to-target reach of the held-instinct x-ray. / 本能透视自镜头到目标的三维距离（含边界）。 */
    public static boolean isWithinXrayRadius(double squaredDistance) {
        return squaredDistance <= XRAY_RADIUS_SQUARED;
    }

    /**
     * Preserves the perception record only inside its original match. The role is not asked (owner 2026-12-01): the
     * record is the content of the ledger its holder keeps across a role change.
     * 仅在原对局内保留感知记录。不询问职业（所有者 2026-12-01）：该记录是持有者换职业后仍保留的感知册的内容。
     */
    public static boolean shouldPreservePerceptionRoundState(UUID storedMatchId, UUID currentMatchId) {
        return storedMatchId != null && storedMatchId.equals(currentMatchId);
    }
}
