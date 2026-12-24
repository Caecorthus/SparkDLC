package dev.caecorthus.sparkdlc.role.witch;

import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.ApprenticeInstinctRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesFactions;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.role.witch.curser.CurserPlayerComponent;
import dev.caecorthus.sparkdlc.role.witch.curser.CurserRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.FirecrackerEntity;
import dev.doctor4t.wathe.entity.NoteEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.OptionalInt;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Instinct policy ({@code FactionInstinctPolicy}) for Witch faction outlines and suppression.
 * 魔女阵营轮廓和压制规则的本能策略（{@code FactionInstinctPolicy}）。
 */
public final class WitchInstinctPolicy {
    private static final int GRAND_WITCH_INSTINCT_PRIORITY = WitchFactionRules.INSTINCT_PRIORITY;
    private static final int OBSCURE_SKIP_PRIORITY = 1_000;

    private WitchInstinctPolicy() {
    }

    /**
     * Only for instinct: a Blade who joined the witches sees like an Accomplice, without taking its kit or colour.
     * 仅用于本能：投靠魔女的对立双刃沿用普通共犯的视野，不继承共犯的能力或身份色。
     */
    public static @Nullable Role roleForInstinct(PlayerEntity player, GameWorldComponent game) {
        Role role = game.getRole(player);
        return isWitchBlade(role, player, game) ? SparkDlcRoles.accomplice() : role;
    }

    private static boolean isWitchBlade(@Nullable Role role, PlayerEntity player, GameWorldComponent game) {
        return RivalBladesRules.isRivalBlades(role)
                && SparkDlcFactions.WITCH.equals(RivalBladesFactions.chosenFaction(player, game));
    }

    static FactionInstinctPolicy.InstinctResult instinctHighlight(
            PlayerEntity viewer,
            Entity target,
            GameWorldComponent gameComponent,
            boolean confirmedServer
    ) {
        Role viewerRole = roleForInstinct(viewer, gameComponent);
        WraithPlayerComponent wraith = WraithPlayerComponent.KEY.get(viewer);
        FactionInstinctPolicy.InstinctResult restrictedWraith = restrictedWraithHighlight(wraith.isRestricted());
        if (restrictedWraith != null) {
            return restrictedWraith;
        }
        boolean viewerAlive = GameFunctions.isPlayerPlayingAndAlive(viewer);
        boolean viewerSpectatingOrCreative = GameFunctions.isPlayerSpectatingOrCreative(viewer);
        boolean curserViewer = viewerRole == SparkDlcRoles.curser();
        boolean curserOutlineEligible = CurserRules.canParticipateInPlayerOutlines(
                confirmedServer,
                gameComponent.isRunning(),
                curserViewer,
                WraithStateService.isActive(viewer),
                WraithStateService.isPromoted(viewer),
                CurserPlayerComponent.KEY.get(viewer).isConfused(),
                viewerSpectatingOrCreative
        );
        // A living Rift Gate occupant is a spectator but keeps this instinct; see shouldUseCustomInstinctHighlight.
        // 存活的裂隙门内玩家虽是旁观者，仍保留此本能；见 shouldUseCustomInstinctHighlight。
        if (curserViewer ? !curserOutlineEligible : !WitchFactionRules.shouldUseCustomInstinctHighlight(viewerAlive)) {
            return unansweredViewerHighlight(
                    viewerRole,
                    target instanceof PlayerEntity,
                    viewerAlive,
                    viewerSpectatingOrCreative
            );
        }
        // The Apprentice's own skill outlines are spell-immune, so they answer before Obscure (owner 2026-10-06 D4).
        // 预备魔女自己的技能描边不受法术影响，因此在障眼之前作答（所有者 2026-10-06 D4）。
        if (target instanceof PlayerEntity apprenticeTarget) {
            FactionInstinctPolicy.InstinctResult apprenticeOutline =
                    ApprenticeInstinctRules.ownSkillHighlight(viewer, apprenticeTarget);
            if (apprenticeOutline != null) {
                return apprenticeOutline;
            }
        }
        if (WitchFactionRules.shouldObscureInstinct(
                WitchWorldComponent.KEY.get(viewer.getWorld()).isInstinctObscured(),
                viewerRole,
                viewerAlive
        )) {
            return FactionInstinctPolicy.InstinctResult.skip(OBSCURE_SKIP_PRIORITY);
        }

        if (isDefaultDroppedInstinctTarget(target)) {
            OptionalInt droppedItemColor = WitchFactionRules.droppedItemInstinctColor(viewerRole);
            if (droppedItemColor.isPresent()) {
                return FactionInstinctPolicy.InstinctResult.show(
                        droppedItemColor.getAsInt(),
                        true,
                        GRAND_WITCH_INSTINCT_PRIORITY
                );
            }
        }

        if (!(target instanceof PlayerEntity targetPlayer)) {
            return null;
        }

        Role targetRole = gameComponent.getRole(targetPlayer);
        if (WitchFactionRules.shouldHardSkipInvisiblePhantom(
                viewerRole,
                targetRole,
                targetPlayer.isInvisible()
        )) {
            return FactionInstinctPolicy.InstinctResult.skip(WitchFactionRules.HIDDEN_PHANTOM_SKIP_PRIORITY);
        }

        FactionInstinctPolicy.InstinctResult exposureOutline =
                ApprenticeInstinctRules.exposureHighlight(viewer, targetPlayer);
        if (exposureOutline != null) {
            return exposureOutline;
        }

        OptionalInt color = WitchFactionRules.instinctColor(viewerRole, targetRole);
        if (color.isEmpty()) {
            return null;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(targetPlayer)
                || GameFunctions.isPlayerSpectatingOrCreative(targetPlayer)) {
            return FactionInstinctPolicy.InstinctResult.skip(GRAND_WITCH_INSTINCT_PRIORITY);
        }
        // Ordinary instinct owns its color; factor knowledge is a client-only last fallback.
        // 普通本能保留自身颜色；因子知识仅由客户端最后补缺。
        int outline = isWitchBlade(targetRole, targetPlayer, gameComponent) ? targetRole.color() : color.getAsInt();
        return FactionInstinctPolicy.InstinctResult.show(outline, true, GRAND_WITCH_INSTINCT_PRIORITY);
    }

    static FactionInstinctPolicy.InstinctResult restrictedWraithHighlight(boolean restricted) {
        return restricted ? FactionInstinctPolicy.InstinctResult.skip(OBSCURE_SKIP_PRIORITY) : null;
    }

    /**
     * The answer for a viewer this policy gives no Witch instinct to. A Witch-faction viewer gets a skip for player
     * targets so the faction core's faction-colour fallback never runs (see
     * {@link WitchFactionRules#shouldSkipUnansweredViewer}); a Wathe-dead spectator, any other viewer and non-player
     * targets (which the fallback ignores) keep null.
     * 此策略不给魔女本能时的答复。魔女阵营观察者对玩家目标得到跳过，使阵营核心的阵营色兜底永不运行
     * （见 {@link WitchFactionRules#shouldSkipUnansweredViewer}）；已死亡的旁观者、其他观察者以及非玩家目标
     * （兜底本就忽略）仍返回 null。
     */
    static FactionInstinctPolicy.InstinctResult unansweredViewerHighlight(
            Role viewerRole,
            boolean playerTarget,
            boolean viewerAlive,
            boolean viewerSpectatingOrCreative
    ) {
        return playerTarget && WitchFactionRules.shouldSkipUnansweredViewer(
                WitchFactionRules.isWitchFactionMember(viewerRole),
                viewerAlive,
                viewerSpectatingOrCreative
        ) ? FactionInstinctPolicy.InstinctResult.skip(GRAND_WITCH_INSTINCT_PRIORITY) : null;
    }

    /**
     * Mirrors Wathe's default killer item instinct targets without granting native killer powers.
     * 同步 wathe 默认杀手物品本能目标，但不授予原生杀手能力。
     */
    private static boolean isDefaultDroppedInstinctTarget(Entity target) {
        return target instanceof ItemEntity
                || target instanceof NoteEntity
                || target instanceof FirecrackerEntity;
    }

}
