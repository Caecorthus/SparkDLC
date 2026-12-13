package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.FactionRoleDefinition;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleAppearanceCondition;
import dev.doctor4t.wathe.api.WatheRoles;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import java.util.HashMap;
import java.util.Map;

public final class DualFacedRoles {
    public static final Identifier INITIAL = SparkDLC.id("dual_faced");
    public static final Identifier GUN = SparkDLC.id("shadow_gunner");
    public static final Identifier BLADE = SparkDLC.id("shadow_blade");
    public static final Identifier AVENGER = SparkDLC.id("dual_faced_avenger");
    public static final Identifier DANCER = SparkDLC.id("lone_dancer");
    private static final Map<Identifier, Role> ROLES = new HashMap<>();
    private static final ThreadLocal<Role> MOMENT_SPRINT_ROLE = new ThreadLocal<>();

    private DualFacedRoles() {}

    /** Wathe draws the initial pair together; the remaining identities only arise in play.
     * Wathe 一次抽取两名双面怜人，其余身份只在局内转职。 */
    public static void register() {
        register(INITIAL, 0xD68CB9, RoleAppearanceCondition.minPlayers(18)).setSpawnGroupSize(2);
        register(GUN, 0x97AEED, context -> false);
        register(BLADE, 0xC489B9, context -> false);
        register(AVENGER, 0xCB4C56, context -> false);
        register(DANCER, 0xC678BF, context -> false);
    }

    private static Role register(Identifier id, int color, RoleAppearanceCondition appearance) {
        Role role = SparkFactionApi.registerRole(FactionRoleDefinition.builder(id, FactionIds.NEUTRAL)
                .nativeWatheFaction(Faction.NEUTRAL)
                .moodType(id.equals(INITIAL) ? Role.MoodType.FAKE : Role.MoodType.NONE)
                .maxSprintTime(id.equals(DANCER) ? -1 : WatheRoles.CIVILIAN.getMaxSprintTime())
                .appearanceCondition(appearance)
                .color(color)
                .build());
        ROLES.put(id, role);
        return role;
    }

    public static Role resolve(Identifier id) {
        return ROLES.get(id);
    }

    public static boolean is(@Nullable Role role, Identifier id) {
        return role != null && id.equals(role.identifier());
    }

    public static boolean seesPartner(@Nullable Role role) {
        return is(role, INITIAL) || isOathRole(role);
    }

    /** Wathe reads the role's stamina cap while ticking this player. / Wathe 在此玩家的移动 tick 中读取职业体力上限。 */
    public static void tickWithMomentStamina(PlayerEntity player, Runnable tick) {
        var world = player.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        Role role = game.getRole(player);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || !isOathRole(role)
                || !DualFacedRound.KEY.get(world).hasMomentStamina(player.getUuid(), world.isClient)) {
            tick.run();
            return;
        }
        Role previous = MOMENT_SPRINT_ROLE.get();
        MOMENT_SPRINT_ROLE.set(role);
        try {
            tick.run();
        } finally {
            if (previous == null) MOMENT_SPRINT_ROLE.remove();
            else MOMENT_SPRINT_ROLE.set(previous);
        }
    }

    /** True only for the role of the pair member whose movement tick is running now. / 仅对当前正在执行移动 tick 的搭档成员的职业为真。 */
    public static boolean hasMomentSprintCap(Role role) {
        return MOMENT_SPRINT_ROLE.get() == role;
    }

    public static boolean isOathRole(@Nullable Role role) {
        return is(role, GUN) || is(role, BLADE);
    }

    /** The Dual-Faced or any role it turns into (Shadow Gunner, Shadow Blade, Avenger, Lone Dancer).
     * 双面怜人或其任一转职（影铳、影刃、复仇者、独舞者）。 */
    public static boolean isAny(@Nullable Role role) {
        return is(role, INITIAL) || is(role, GUN) || is(role, BLADE) || is(role, AVENGER) || is(role, DANCER);
    }
}
