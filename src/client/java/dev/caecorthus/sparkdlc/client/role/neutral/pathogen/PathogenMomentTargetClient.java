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
import java.util.List;

/**
 * Keeps NoellesRoles' Pathogen prompt on the player the ability key will really hit during the Pathogen Moment. The
 * prompt names {@code NoellesrolesClient.pathogenNearestTarget}, which NoellesRoles computes in the default phase of
 * the end client tick: the nearest player its compass seeks (in the moment the nearest one without the Virus, see
 * {@code NoellesPathogenMomentCompassMixin}), whether or not the key can reach it. The server acts on the player
 * {@link PathogenRules#pickMomentTarget} names ({@code PathogenMomentService.useMomentAbility}): the nearest player in
 * range and in sight without the Virus gets it, else the nearest carrier is detonated. In a phase after the default
 * one, while the moment runs, a living Pathogen gets that same player as the prompt's target, and
 * {@link #promptKey} turns the prompt's {@code tip.pathogen.infect} key into {@link #GIVE_VIRUS_KEY} or
 * {@link #DETONATE_KEY} (through {@code TranslatableTextContentPathogenDetonateMixin}). The compass itself (arrow and
 * distance) stays on the nearest player without the Virus (owner 2026-12-14), unless nobody is left for it. With no
 * target for the key NoellesRoles' own target and wording stand. Same rule as the server: living, not a Pathogen, not
 * swallowed, not vetoed for direct skills, nearer than the range, in sight.
 * 让 NoellesRoles 的病原体提示在病原时刻中指向技能键真正会作用的玩家。提示指向 {@code NoellesrolesClient.pathogenNearestTarget}，
 * 由 NoellesRoles 在客户端刻末的默认阶段计算：其指针寻找的最近玩家（时刻中为最近的未携带病毒者，见
 * {@code NoellesPathogenMomentCompassMixin}），不论技能键是否够得到。服务端作用于 {@link PathogenRules#pickMomentTarget} 指定的
 * 玩家（{@code PathogenMomentService.useMomentAbility}）：范围内视线中最近的未携带病毒者带上病毒，否则引爆最近的带毒者。在默认阶段
 * 之后的阶段里、时刻进行期间，存活病原体的提示目标改为同一名玩家，并由 {@link #promptKey} 把提示的 {@code tip.pathogen.infect}
 * 键换成 {@link #GIVE_VIRUS_KEY} 或 {@link #DETONATE_KEY}（经 {@code TranslatableTextContentPathogenDetonateMixin}）。指针本身
 * （箭头与距离）仍指向最近的未携带病毒者（所有者 2026-12-14），除非已经没有这样的人。技能键没有目标时保留 NoellesRoles 自己的目标
 * 与措辞。规则与服务端相同：存活、不是病原体、未被吞下、未被直接技能选择否决、距离小于范围、在视线内。
 */
public final class PathogenMomentTargetClient {
    public static final String INFECT_KEY = "tip.pathogen.infect";
    public static final String GIVE_VIRUS_KEY = "tip.sparkdlc.pathogen.give_virus";
    public static final String DETONATE_KEY = "tip.sparkdlc.pathogen.detonate";
    private static final Identifier PHASE = SparkDLC.id("pathogen_moment_target");
    private static boolean registered;
    private static volatile @Nullable PathogenRules.MomentAction prompt;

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

    /**
     * The key NoellesRoles' prompt {@code key} is built with right now: its own, unless it is the infect prompt while
     * the moment's key gives the Virus or detonates.
     * NoellesRoles 的提示键 {@code key} 此刻实际使用的键：原样返回，除非它是感染提示且时刻中的技能键此刻会给予病毒或引爆。
     */
    public static String promptKey(String key) {
        PathogenRules.MomentAction action = prompt;
        if (action == null || !INFECT_KEY.equals(key)) {
            return key;
        }
        return action == PathogenRules.MomentAction.DETONATE ? DETONATE_KEY : GIVE_VIRUS_KEY;
    }

    private static void tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        PathogenRules.MomentTarget pick = momentTarget(client);
        PlayerEntity target = pick == null ? null : client.world.getPlayerByUuid(pick.id());
        prompt = target == null ? null : pick.action();
        if (target == null || target == NoellesrolesClient.pathogenNearestTarget) {
            return;
        }
        if (NoellesrolesClient.pathogenNearestTarget == null) {
            // Nobody left for the compass: it shows the key's target, which stands within 3 blocks, without an arrow.
            // 指针已没有可指的人：显示技能键的目标，它就在 3 格内，不带箭头。
            NoellesrolesClient.pathogenNearestTargetDistance = Math.sqrt(client.player.squaredDistanceTo(target));
            NoellesrolesClient.pathogenTargetDirection = "";
            NoellesrolesClient.pathogenTargetVertical = "";
        }
        NoellesrolesClient.pathogenNearestTarget = target;
    }

    /**
     * The player the server's {@code PathogenMomentService.useMomentAbility} would act on, by the same rule
     * ({@link PathogenRules#pickMomentTarget}, the direct-skill selection vetoes, the same tie-break); none while the
     * ability cools down, so the prompt then stays on NoellesRoles' compass target.
     * 服务端 {@code PathogenMomentService.useMomentAbility} 会作用的玩家，按同一规则（{@link PathogenRules#pickMomentTarget}、
     * 直接技能选择否决、相同的平局裁决）；技能冷却中时为空，这样提示仍停在 NoellesRoles 的指针目标上。
     */
    private static @Nullable PathogenRules.MomentTarget momentTarget(MinecraftClient client) {
        ClientPlayerEntity viewer = client.player;
        if (viewer == null || client.world == null || !PathogenMomentWorldComponent.isActive(client.world)
                || !PathogenVisibility.isPathogen(viewer) || !GameFunctions.isPlayerPlayingAndAlive(viewer)
                || NoellesTaotieSeekerBridge.isSwallowed(viewer)
                || AbilityPlayerComponent.KEY.get(viewer).getCooldown() > 0) {
            return null;
        }
        double rangeSquared = PathogenRules.ABILITY_RANGE * PathogenRules.ABILITY_RANGE;
        List<PathogenRules.MomentCandidate> candidates = new ArrayList<>();
        for (PlayerEntity other : client.world.getPlayers()) {
            if (other == viewer) {
                continue;
            }
            double distanceSquared = viewer.squaredDistanceTo(other);
            if (distanceSquared >= rangeSquared) {
                continue;
            }
            boolean eligible = GameFunctions.isPlayerPlayingAndAlive(other)
                    && !PathogenVisibility.isPathogen(other)
                    && !NoellesTaotieSeekerBridge.isSwallowed(other)
                    && DirectSkillTargeting.allows(viewer, other);
            candidates.add(new PathogenRules.MomentCandidate(other.getUuid(), distanceSquared, eligible,
                    eligible && viewer.canSee(other), VirusCarrierComponent.isCarrier(other)));
        }
        return PathogenRules.pickMomentTarget(candidates);
    }
}
