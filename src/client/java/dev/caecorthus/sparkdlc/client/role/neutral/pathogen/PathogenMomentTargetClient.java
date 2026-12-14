package dev.caecorthus.sparkdlc.client.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenMomentWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenRules;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenVisibility;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusCarrierComponent;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps NoellesRoles' Pathogen prompt on the player the ability key will really hit during the Pathogen Moment. The
 * prompt ({@code NoellesrolesClient.pathogenNearestTarget}, computed by NoellesRoles in the default phase of the end
 * client tick) names the nearest UNINFECTED player, but in the moment the server detonates the nearest carrier in range
 * first ({@code PathogenMomentService.tryDetonate}), and a carrier is always infected. In a phase after the default one,
 * while the moment runs, a living Pathogen whose nearest carrier is within the ability range and in sight gets that
 * carrier as the prompt's target (compass strings cleared, it stands within 3 blocks), and {@link #promptsDetonation}
 * turns the prompt's {@code tip.pathogen.infect} key into {@link #DETONATE_KEY} (through
 * {@code TranslatableTextContentPathogenDetonateMixin}). Otherwise NoellesRoles' own target and wording stand. Same
 * rule as the server: living, not a Pathogen, not swallowed, a carrier, nearer than the range, in sight.
 * 让 NoellesRoles 的病原体提示在病原时刻中指向技能键真正会作用的玩家。提示（{@code NoellesrolesClient.pathogenNearestTarget}，由
 * NoellesRoles 在客户端刻末的默认阶段计算）指向最近的未感染玩家，但时刻中服务端会先引爆范围内最近的带毒者
 * （{@code PathogenMomentService.tryDetonate}），而带毒者必然已被感染。在默认阶段之后的阶段里、时刻进行期间，存活病原体若最近的带毒者
 * 在技能范围内且在视线中，提示目标就改为该带毒者（罗盘文字清空，它就在 3 格内），并由 {@link #promptsDetonation} 把提示的
 * {@code tip.pathogen.infect} 键换成 {@link #DETONATE_KEY}（经 {@code TranslatableTextContentPathogenDetonateMixin}）。否则保留
 * NoellesRoles 自己的目标与措辞。规则与服务端相同：存活、不是病原体、未被吞下、是带毒者、距离小于范围、在视线内。
 */
public final class PathogenMomentTargetClient {
    public static final String INFECT_KEY = "tip.pathogen.infect";
    public static final String DETONATE_KEY = "tip.sparkdlc.pathogen.detonate";
    private static final Identifier PHASE = SparkDLC.id("pathogen_moment_target");
    private static boolean registered;
    private static volatile boolean detonating;

    private PathogenMomentTargetClient() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, PHASE);
        ClientTickEvents.END_CLIENT_TICK.register(PHASE, client -> tick());
    }

    /** Whether the prompt now names a carrier to detonate. / 提示此刻是否指向要引爆的带毒者。 */
    public static boolean promptsDetonation() {
        return detonating;
    }

    private static void tick() {
        PlayerEntity carrier = carrierTarget(MinecraftClient.getInstance());
        detonating = carrier != null;
        if (carrier != null) {
            NoellesrolesClient.pathogenNearestTarget = carrier;
            NoellesrolesClient.pathogenNearestTargetDistance = Math.sqrt(
                    MinecraftClient.getInstance().player.squaredDistanceTo(carrier));
            NoellesrolesClient.pathogenTargetDirection = "";
            NoellesrolesClient.pathogenTargetVertical = "";
        }
    }

    /**
     * The carrier the server's {@code PathogenMomentService.nearestCarrier} would pick, by the same rule
     * ({@link PathogenRules#pickAbilityTarget}, the direct-skill selection vetoes, the same tie-break); none while the
     * ability cools down, so NoellesRoles' compass keeps the nearest uninfected player then.
     * 服务端 {@code PathogenMomentService.nearestCarrier} 会选中的带毒者，按同一规则（{@link PathogenRules#pickAbilityTarget}、
     * 直接技能选择否决、相同的平局裁决）；技能冷却中时为空，这样 NoellesRoles 的指针仍指向最近的未感染玩家。
     */
    private static @Nullable PlayerEntity carrierTarget(MinecraftClient client) {
        ClientPlayerEntity viewer = client.player;
        if (viewer == null || client.world == null || !PathogenMomentWorldComponent.isActive(client.world)
                || !PathogenVisibility.isPathogen(viewer) || !GameFunctions.isPlayerPlayingAndAlive(viewer)
                || NoellesTaotieSeekerBridge.isSwallowed(viewer)
                || AbilityPlayerComponent.KEY.get(viewer).getCooldown() > 0) {
            return null;
        }
        double rangeSquared = PathogenRules.ABILITY_RANGE * PathogenRules.ABILITY_RANGE;
        List<PathogenRules.SpreadCandidate> candidates = new ArrayList<>();
        Map<UUID, PlayerEntity> byId = new HashMap<>();
        for (PlayerEntity other : client.world.getPlayers()) {
            if (other == viewer) {
                continue;
            }
            double distanceSquared = viewer.squaredDistanceTo(other);
            if (distanceSquared >= rangeSquared) {
                continue;
            }
            boolean eligible = VirusCarrierComponent.isCarrier(other)
                    && GameFunctions.isPlayerPlayingAndAlive(other)
                    && !PathogenVisibility.isPathogen(other)
                    && !NoellesTaotieSeekerBridge.isSwallowed(other)
                    && DirectSkillTargeting.allows(viewer, other);
            candidates.add(new PathogenRules.SpreadCandidate(other.getUuid(), distanceSquared, eligible,
                    eligible && viewer.canSee(other)));
            byId.put(other.getUuid(), other);
        }
        UUID chosen = PathogenRules.pickAbilityTarget(candidates);
        return chosen == null ? null : byId.get(chosen);
    }
}
