package dev.caecorthus.sparkdlc.skill;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillDefinition;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.ApprenticeResonance;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;


public final class WitchSkillUseService {
    /** Player-affect action id of a targeted witch skill. / 目标型魔女技能的玩家影响行为 id。 */
    private static final Identifier SKILL_ACTION = Identifier.of("sparkdlc", "witch_skill");

    private WitchSkillUseService() {
    }

    public static boolean use(ServerPlayerEntity player, Optional<UUID> targetUuid) {
        if (protectedTarget(player, targetUuid)) {
            return false;
        }
        ServerWorld world = player.getServerWorld();
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);
        Role role = gameComponent.getRole(player);
        if (!canCast(player, role)) {
            return false;
        }
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
        WitchSkillDefinition skill = readySkill(player, role, component, component.getActiveSkillId());
        if (skill == null) {
            return false;
        }

        // The global veto is silent. A missing target in this world is reported only once the skill is ready.
        // 全服目标保护静默拒绝；本世界找不到目标时，只有技能已就绪才提示。
        ServerPlayerEntity target = null;
        if (targetUuid.isPresent()) {
            if (world.getPlayerByUuid(targetUuid.get()) instanceof ServerPlayerEntity serverTarget) {
                target = serverTarget;
            } else {
                send(player, "message.sparkdlc.skill.unavailable");
                return false;
            }
        }

        WitchSkillUseResult result = skill.use(new WitchSkillUseContext(world, gameComponent, player, role, skill, target));
        return settle(player, component, skill, result);
    }

    private static boolean protectedTarget(ServerPlayerEntity player, Optional<UUID> targetUuid) {
        // Guards targeted witch skills before the skill body and cooldown policy run: an online target the
        // player-affect policies protect ends the use here, silently and at no cost.
        // 在目标型魔女技能主体与冷却策略运行前拦截使用：受玩家影响策略保护的在线目标让这次使用就此结束，没有提示也没有代价。
        ServerPlayerEntity guardedTarget = targetUuid
                .map(uuid -> player.getServer().getPlayerManager().getPlayer(uuid))
                .orElse(null);
        return guardedTarget != null && (!DirectSkillTargeting.allows(player, guardedTarget)
                || !SparkFactionApi.allowsPlayerAction(player, guardedTarget, SKILL_ACTION));
    }

    private static boolean canCast(ServerPlayerEntity player, @Nullable Role role) {
        if (!SparkDlcRoles.isSkillRole(role)) {
            send(player, "message.sparkdlc.skill.not_witch");
            return false;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
            send(player, "message.sparkdlc.skill.dead");
            return false;
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(player)) {
            return false;
        }
        // The skill packets are outside the traits' own packet gate, so the shared skill packet asks SparkTraitsApi
        // itself, as every dedicated skill handler already does: without this a silenced effective killer (Ninja
        // parry, Focused Footsteps, Kidnapper drag) or a Last Escape player still used the skill.
        // Wathe-dead Wraiths never reach this line.
        // 技能数据包不在词条功能的数据包拦截范围内，因此共享技能包与所有自有流程技能处理器一样主动查询 SparkTraitsApi：
        // 否则被沉默的有效杀手（忍者招架、专注脚步、绑架者拖尸）或处于脱险的玩家仍能使用技能。
        // Wathe 判定已死亡的冤魂到不了这一行。
        if (SparkTraitsApi.isRoleSkillBlocked(player)) {
            send(player, "message.sparkdlc.skill.unavailable");
            return false;
        }
        return true;
    }

    private static @Nullable WitchSkillDefinition readySkill(ServerPlayerEntity player, @Nullable Role role,
                                                             WitchPlayerComponent component, @Nullable Identifier id) {
        WitchSkillDefinition skill = id == null ? null : WitchSkillRegistry.get(id);
        WitchSkillUseReadiness.Refusal refusal = WitchSkillUseReadiness.refusal(role, component, id, skill);
        if (refusal == null) {
            return skill;
        }
        send(player, refusal.messageKey(), refusal.messageArgs());
        if (refusal.clearComponent()) {
            component.clear();
        }
        return null;
    }

    private static boolean settle(ServerPlayerEntity player, WitchPlayerComponent component,
                                  WitchSkillDefinition skill, WitchSkillUseResult result) {
        if (!result.accepted()) {
            send(player, result.messageKey() == null ? "message.sparkdlc.skill.unavailable" : result.messageKey());
            return false;
        }

        WitchSkillCooldownPolicy.afterUse(component, skill, result);
        // Apprentice Magic Resonance (owner D1); it filters the caster's role itself.
        // 预备魔女的魔力共鸣（所有者 D1）；施法者职业由其自行过滤。
        ApprenticeResonance.onWitchCast(player, player.getPos());
        if (result.messageKey() != null) {
            send(player, result.messageKey());
        }
        return true;
    }

    /**
     * Readiness gate for a role skill that runs its own request/session packets instead of {@link #use}: the active
     * skill must be {@code skillId} and the shared cooldown must have ended. Sends the same action-bar refusal as
     * {@link #use}; role, life and Fear checks stay with the caller.
     * 供使用自有请求/会话数据包（而非 {@link #use}）的职业技能使用的就绪检查：当前技能必须为 {@code skillId}，
     * 且共享冷却已结束。拒绝时发送与 {@link #use} 相同的动作栏提示；职业、存活与恐惧检查由调用方负责。
     */
    public static boolean checkDedicatedSkillReady(ServerPlayerEntity player, @Nullable Identifier skillId) {
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
        Identifier activeSkillId = component.getActiveSkillId();
        if (skillId == null || !skillId.equals(activeSkillId)) {
            send(player, "message.sparkdlc.skill.no_skill");
            return false;
        }
        Role role = GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player);
        return readySkill(player, role, component, activeSkillId) != null;
    }

    /**
     * Starts the registered post-use cooldown for a dedicated-flow skill on the shared skill cooldown, so the
     * bottom-right HUD shows it exactly like a generic use.
     * 在共享技能冷却上为自有流程技能启动注册的使用后冷却，右下角 HUD 的显示与通用使用完全一致。
     */
    public static void startDedicatedSkillCooldown(ServerPlayerEntity player, @Nullable Identifier skillId) {
        WitchSkillDefinition skill = skillId == null ? null : WitchSkillRegistry.get(skillId);
        if (skill == null) {
            return;
        }
        WitchPlayerComponent.KEY.get(player).setCooldownTicks(skill.cooldownTicks());
    }

    private static void send(ServerPlayerEntity player, String translationKey, Object... args) {
        player.sendMessage(Text.translatable(translationKey, args), true);
    }
}
