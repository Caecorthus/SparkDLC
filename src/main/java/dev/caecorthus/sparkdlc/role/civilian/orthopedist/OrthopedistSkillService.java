package dev.caecorthus.sparkdlc.role.civilian.orthopedist;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import java.util.UUID;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;

/**
 * Server-authoritative Orthopedist lifecycle, validation, effect application, and replay recording.
 * 骨科大夫的服务端权威生命周期、校验、效果应用与回放记录入口。
 */
public final class OrthopedistSkillService {
    private static final String ACTION_BONE_SETTING = "bone_setting";
    private static final String ACTION_HEAL_FRACTURE = "heal_fracture";
    private static final BodyPart[] LIMBS = {
            BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_ARM, BodyPart.RIGHT_ARM
    };
    private static boolean replayRegistered;

    private OrthopedistSkillService() {
    }

    public static synchronized void registerReplayFormatter() {
        if (replayRegistered) {
            return;
        }
        replayRegistered = true;
        ReplayRegistry.registerSkillFormatter(OrthopedistRules.ROLE_ID, OrthopedistSkillService::formatReplay);
    }

    public static void assignForRole(ServerPlayerEntity player, Role role) {
        OrthopedistPlayerComponent.KEY.get(player).assignForRole(role);
        if (isOrthopedist(role)) {
            // A newly assigned viewer may already track buffed players, so refresh their public effect bits now.
            // 新分配的观察者可能早已追踪带正骨的玩家，因此此时补发公开效果标记。
            for (ServerPlayerEntity target : player.getServerWorld().getPlayers()) {
                OrthopedistPlayerComponent.KEY.sync(target);
            }
        }
    }

    public static void clearPlayer(ServerPlayerEntity player) {
        OrthopedistPlayerComponent.KEY.get(player).clear();
    }

    /** {@link #clearPlayer} for a Last Stand survivor: Exoskeleton layers stay. / 背水一战存活者所用的 {@link #clearPlayer}：保留外骨骼层数。 */
    public static void clearPlayerKeepingExoskeleton(ServerPlayerEntity player) {
        OrthopedistPlayerComponent.KEY.get(player).clearKeepingExoskeleton();
    }

    public static void use(ServerPlayerEntity caster) {
        GameWorldComponent game = GameWorldComponent.KEY.get(caster.getWorld());
        OrthopedistPlayerComponent component = OrthopedistPlayerComponent.KEY.get(caster);
        if (!game.isRunning()
                // Widened by the Black Raven acting overlay; getRole stays raw. / 黑羽鸦扮演覆盖层会放宽此判定；getRole 仍为真实身份。
                || !game.isRole(caster, SparkDlcRoles.orthopedist())
                || !GameFunctions.isPlayerPlayingAndAlive(caster)
                || component.getCooldownTicks() > 0) {
            return;
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(caster)) {
            return;
        }

        ServerPlayerEntity target = OrthopedistTargeting.findAimedPlayer(caster);
        if (target == null || !OrthopedistRules.canAttempt(
                true,
                true,
                false,
                component.getCooldownTicks(),
                GameFunctions.isPlayerPlayingAndAlive(target),
                caster.canSee(target),
                caster.squaredDistanceTo(target)
        )) {
            caster.sendMessage(Text.translatable("message.sparkdlc.orthopedist.no_target"), true);
            return;
        }

        OrthopedistRules.TargetAction action = OrthopedistRules.targetAction(
                fractures(target),
                target.hasStatusEffect(OrthopedistEffects.boneSetting())
        );
        if (action == OrthopedistRules.TargetAction.REJECT_ALREADY_ACTIVE) {
            caster.sendMessage(Text.translatable(
                    "message.sparkdlc.orthopedist.already_active",
                    target.getDisplayName()
            ), true);
            return;
        }

        String replayAction;
        if (action == OrthopedistRules.TargetAction.HEAL_FRACTURE && healOneFracture(target)) {
            replayAction = ACTION_HEAL_FRACTURE;
        } else {
            target.addStatusEffect(new StatusEffectInstance(
                    OrthopedistEffects.boneSetting(),
                    OrthopedistRules.BONE_SETTING_TICKS,
                    0,
                    false,
                    true,
                    true
            ));
            OrthopedistPlayerComponent.KEY.get(target).refreshBoneSettingState();
            replayAction = ACTION_BONE_SETTING;
        }
        target.addStatusEffect(new StatusEffectInstance(
                StatusEffects.SPEED,
                OrthopedistRules.SPEED_TICKS,
                0,
                false,
                true,
                true
        ));
        component.setCooldownTicks(OrthopedistRules.POST_USE_COOLDOWN_TICKS);
        recordUse(caster, target, replayAction);
    }

    /**
     * The target's fractures the skill can heal: with health mode on (the body pool covers the target, owner
     * 2026-12-01) its fractured limbs, since a trap then fractures a leg instead of adding a layer; otherwise its
     * Hunter fracture layers, as before. A destroyed limb that is not fractured is no fracture.
     * 技能可治疗的目标骨折数：血量模式开启时（部位血量池覆盖该目标，所有者 2026-12-01）为其骨折的肢体数，因为此时捕兽夹折断
     * 一条腿而不是添加骨折层；否则照旧为猎人骨折层数。未骨折的损毁肢体不算骨折。
     */
    private static int fractures(ServerPlayerEntity target) {
        if (!BodyDamageService.applies(target)) {
            return HunterPlayerComponent.KEY.get(target).getFractureLayers();
        }
        int fractured = 0;
        for (BodyPart limb : LIMBS) {
            if (BodyConditions.isFractured(target, limb)) {
                fractured++;
            }
        }
        return fractured;
    }

    /**
     * Heals one fracture of the target: with health mode on one fractured limb (legs before arms, left before right,
     * {@link BodyConditions#healOneFracture}), otherwise one Hunter fracture layer. / 治愈目标的一处骨折：血量模式开启时
     * 治愈一条骨折的肢体（先腿后臂、先左后右，{@link BodyConditions#healOneFracture}），否则治愈一层猎人骨折。
     */
    private static boolean healOneFracture(ServerPlayerEntity target) {
        if (BodyDamageService.applies(target)) {
            return BodyConditions.healOneFracture(target) != null;
        }
        return HunterPlayerComponent.KEY.get(target).healOneFractureLayer();
    }

    private static void recordUse(ServerPlayerEntity caster, ServerPlayerEntity target, String action) {
        NbtCompound extra = new NbtCompound();
        extra.putString("action", action);
        GameRecordManager.recordSkillUse(caster, OrthopedistRules.ROLE_ID, target, extra);
    }

    private static Text formatReplay(
            GameRecordEvent event,
            GameRecordManager.MatchRecord match,
            ServerWorld world
    ) {
        NbtCompound data = event.data();
        if (!data.containsUuid("actor") || !data.containsUuid("target")) {
            return null;
        }
        String action = data.getString("action");
        String translationKey = switch (action) {
            case ACTION_HEAL_FRACTURE -> "replay.skill.sparkdlc.orthopedist.heal_fracture";
            case ACTION_BONE_SETTING -> "replay.skill.sparkdlc.orthopedist.bone_setting";
            default -> null;
        };
        if (translationKey == null) {
            return null;
        }

        UUID actorUuid = data.getUuid("actor");
        UUID targetUuid = data.getUuid("target");
        var playerInfo = ReplayGenerator.getPlayerInfoCache(match);
        return Text.translatable(
                translationKey,
                ReplayGenerator.formatPlayerName(actorUuid, playerInfo),
                ReplayGenerator.formatPlayerName(targetUuid, playerInfo)
        );
    }

    private static boolean isOrthopedist(Role role) {
        return role != null && OrthopedistRules.ROLE_ID.equals(role.identifier());
    }
}
