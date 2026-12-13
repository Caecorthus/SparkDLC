package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Stowaway contract: stable role values and pure role predicates.
 * 偷渡客契约：稳定的职业数值与纯职业判断。
 */
public final class StowawayRules {
    public static final Identifier ROLE_ID = SparkDLC.id("stowaway");
    /** Gray-green role color. / 灰绿色职业颜色。 */
    public static final int COLOR = 0x6E8B6E;
    public static final Identifier CAMOUFLAGE_SKILL = SparkDLC.id("stowaway_camouflage");
    public static final Identifier WHISTLE_SKILL = SparkDLC.id("stowaway_whistle");
    public static final int OPENING_TICKS = 60 * 20;
    public static final int CAMOUFLAGE_TICKS = 60 * 20;
    public static final int WHISTLE_TICKS = 30 * 20;
    public static final int HEARTBEAT_MAX = 100;
    public static final int AUTO_WHISTLE_HEARTBEAT = 10;
    public static final double HEARTBEAT_RANGE = 8.0;
    public static final float WHISTLE_RANGE = 12.0F;
    public static final int WHISTLE_GOLD = 50;
    public static final int LOCKPICK_PRICE = 200;
    /**
     * Width factor of a camouflaged Stowaway's box, both horizontal axes (owner 2026-12-12; {@link StowawayBody}).
     * 已变色偷渡客碰撞箱的宽度系数，两个水平轴（所有者 2026-12-12；{@link StowawayBody}）。
     */
    public static final float CAMOUFLAGE_WIDTH_SCALE = 0.5F;

    private StowawayRules() {
    }

    public static boolean isStowaway(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }
}
