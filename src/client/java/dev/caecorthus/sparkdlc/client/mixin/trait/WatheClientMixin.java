package dev.caecorthus.sparkdlc.client.mixin.trait;

import dev.caecorthus.sparkdlc.client.item.lethalmark.LethalMarkClient;
import dev.caecorthus.sparkdlc.client.role.killer.timestealer.TimeTheftClientHighlight;
import dev.caecorthus.sparkdlc.client.role.civilian.coroner.CoronerClientHooks;
import dev.caecorthus.sparkdlc.client.role.killer.commander.CommanderClient;
import dev.caecorthus.sparkdlc.client.role.killer.blackraven.BlackRavenInstinctClientHooks;
import dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeTaskMarkInstinctHooks;
import dev.caecorthus.sparkdlc.client.role.killer.remilia.RemiliaSisterSight;
import dev.caecorthus.sparkdlc.client.role.killer.remiliaservant.RemiliaServantInstinctRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.trait.instinct.GoingDarkInstinctClientHooks;
import dev.caecorthus.sparkdlc.client.trait.instinct.ImpostorKillerView;
import dev.caecorthus.sparkdlc.client.trait.instinct.InstinctViewerContext;
import dev.caecorthus.sparkdlc.client.trait.instinct.PartyAnimalInstinctClientHooks;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConsciencePoisonerService;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceSerialKillerService;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionTraitService;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveInstinctService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterFeatureService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = WatheClient.class, remap = false)
public abstract class WatheClientMixin {
    @Inject(method = "isKiller", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$impostorCanUseInstinct(CallbackInfoReturnable<Boolean> cir) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        PlayerEntity player = MinecraftClient.getInstance().player;
        if (InstinctViewerContext.viewerHasImpostor(player)) {
            cir.setReturnValue(true);
        }
    }

    /**
     * The Impostor's instinct takes the killer's path ({@link ImpostorKillerView}): while a living Impostor holds the
     * instinct key, the event is asked as if the viewer were a plain killer, and Wathe's native killer colours follow
     * when no listener answers. Without the key the Impostor sees what its civilian role sees.
     * 内鬼本能走杀手的路径（{@link ImpostorKillerView}）：存活内鬼按住本能键时，以普通杀手身份询问事件；没有监听器作答时
     * 由 Wathe 原生杀手颜色接手。不按键时内鬼看到的与其平民职业相同。
     */
    @WrapOperation(
            method = "getInstinctHighlight",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/api/event/GetInstinctHighlight;getHighlight(Lnet/minecraft/entity/Entity;)Ldev/doctor4t/wathe/api/event/GetInstinctHighlight$HighlightResult;"
            )
    )
    private static GetInstinctHighlight.HighlightResult sparkdlc$impostorAsksTheEventAsAKiller(
            GetInstinctHighlight event,
            Entity target,
            Operation<GetInstinctHighlight.HighlightResult> original
    ) {
        PlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null
                || !SparkDlcServerConnection.isConfirmedServer()
                || !WatheClient.isInstinctEnabled()
                || !WatheClient.isPlayerPlayingAndAlive()
                || !InstinctViewerContext.viewerHasImpostor(viewer)) {
            return original.call(event, target);
        }
        return ImpostorKillerView.during(viewer.getUuid(), () -> original.call(event, target));
    }

    @Inject(method = "getInstinctHighlight", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$effectiveInstinctHighlight(Entity target, CallbackInfoReturnable<Integer> cir) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        PlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null) {
            return;
        }
        // Wathe asks for every visible entity twice per frame, so viewer-only facts come from one per-frame context.
        // Wathe 每帧为每个可见实体询问两次，因此仅与观察者有关的事实取自每帧一份的上下文。
        InstinctViewerContext context = InstinctViewerContext.of(viewer);
        if (!(target instanceof PlayerEntity playerTarget)) {
            sparkdlc$nonPlayerInstinctHighlight(context, target, cir);
            return;
        }

        if (playerTarget.getUuid().equals(context.depressionPsychoAttacker())) {
            cir.setReturnValue(DepressionTraitService.ATTACKER_HIGHLIGHT_COLOR);
            return;
        }
        if (playerTarget.getUuid().equals(context.depressionCounterTarget())) {
            cir.setReturnValue(DepressionTraitService.VICTIM_HIGHLIGHT_COLOR);
            return;
        }

        GameWorldComponent game = context.game();
        TraitPlayerComponent targetTraits = TraitPlayerComponent.KEY.get(playerTarget);
        if (context.finalMomentActive()
                && game.hasAnyRole(playerTarget)
                && GameFunctions.isPlayerPlayingAndAlive(playerTarget)) {
            // Final Moment must beat Last Stand's normal killer-instinct hiding.
            // 终局时刻必须优先于背水一战的普通杀手本能隐藏。
            cir.setReturnValue(LastStandFinalMomentService.finalMomentHighlightColorForViewer(
                    viewer,
                    playerTarget,
                    game,
                    context.traitWorld().isFinalMomentLooseEnd(playerTarget.getUuid()),
                    // Answering here skips the Coroner disguise event, so ask the Coroner for the disguise color.
                    // 这里提前返回会跳过验尸官伪装事件，因此直接向验尸官查询伪装色。
                    CoronerClientHooks.resolveKillerDisguiseInstinctColor(playerTarget)
            ));
            return;
        }
        if (context.canSeeSpectatorInformation()) {
            // Last Stand targets can be hidden while pending or after revival, so spectator instinct needs a bypass.
            // 背水一战目标在等待复活或复活后都可能被隐藏，因此旁观透视需要单独放行。
            int highlight = LastStandService.spectatorLastStandHighlightColor(
                    true,
                    context.instinctEnabled(),
                    targetTraits.isLastStandPending(),
                    targetTraits.isKillerInstinctHidden(),
                    game.getRole(playerTarget)
            );
            if (highlight != -1) {
                cir.setReturnValue(highlight);
            }
            return;
        }

        if (GoingDarkInstinctClientHooks.shouldSuppress(context, playerTarget)) {
            cir.setReturnValue(-1);
            return;
        }

        // MorphlingCorpseInstinctClient handles the corpse cloak and its killer-teammate exception.
        // 变形者的尸体隐蔽及其杀手队友例外由 MorphlingCorpseInstinctClient 处理。
        MorphlingPlayerComponent morphling = MorphlingPlayerComponent.KEY.get(playerTarget);

        // The caster of a kind Otherworld is outlined for every alignment, ahead of the invisibility veto below.
        // 善良里世界的开启者对所有阵营都有描边，先于下方的隐身否决。
        if (SpecterFeatureService.seesKindSpecter(viewer, playerTarget)) {
            cir.setReturnValue(SpecterRules.COLOR);
            return;
        }

        // Phantom invisibility must beat the traits' effective-alignment instinct overlays.
        // Only effective-killer viewers receive the Conscience flag; others treat the target like any Phantom.
        // 幽灵隐身优先于词条的有效阵营本能高亮覆盖。
        // 只有有效杀手观察者能收到善良标记；其他观察者把目标当作普通幽灵处理。
        if (EffectiveInstinctService.shouldSkipInvisibleTargetFromEffectiveInstinct(
                playerTarget.isInvisible(),
                EffectiveInstinctService.isConscienceVisibleToInstinct(playerTarget),
                targetTraits.isLastStandPending(),
                targetTraits.isKillerInstinctHidden()
        )) {
            cir.setReturnValue(-1);
            return;
        }

        // NoellesRoles serial-killer targets are always visible unless invisible; keep that before Conscience range logic.
        // NoellesRoles 的连环杀手目标不受善良本能距离限制（隐身时除外），先保留原目标高亮。
        if (ConscienceSerialKillerService.shouldUseSerialKillerTargetHighlight(
                context.isSerialKiller(),
                context.serialKillerTargets().isCurrentTarget(playerTarget.getUuid()),
                playerTarget.isInvisible()
        )) {
            cir.setReturnValue(Noellesroles.SERIAL_KILLER.color());
            return;
        }

        boolean targetHasBluePoison = targetTraits.hasConsciencePoison();
        boolean targetHasNormalPoison = PlayerPoisonComponent.KEY.get(playerTarget).poisonTicks > 0;
        // Like NoellesRoles' Toxicologist outline, blue poison never reveals an invisible target.
        // 与 NoellesRoles 毒理学家描边一致，蓝毒不会暴露隐身目标。
        if (targetHasBluePoison
                && context.isToxicologist()
                && !playerTarget.isInvisible()
                && viewer.canSee(playerTarget)) {
            cir.setReturnValue(ConsciencePoisonerService.poisonHighlightColor(
                    targetHasNormalPoison,
                    true,
                    Noellesroles.TOXICOLOGIST.color()
            ));
            return;
        }

        /*
         * The Black Raven is an always-civilian police role (2026-10-21): while it holds the instinct key,
         * players it has sensed within 8 blocks show one raven-feather color. This priority-1000 HEAD callback runs
         * before the priority-2000 HEAD hook of BlackRavenInstinctPriorityMixin, so the Black Raven is asked here,
         * ahead of the Conscience and effective-killer branches below, for every viewer. null means the Black Raven
         * does not take over; a color or -1 is final.
         * 黑羽鸦现为始终属于好人的警察身份（2026-10-21）：按住本能键时，8 格内被感知过的玩家显示
         * 统一的鸦羽色描边。此优先级 1000 的 HEAD 回调早于 BlackRavenInstinctPriorityMixin 优先级 2000 的 HEAD 钩子
         * 执行，因此对所有观察者都在下方善良与有效杀手分支之前，先直接询问黑羽鸦。返回 null 表示不接管；返回颜色
         * 或 -1 即为最终结果，词条分支不再覆盖。
         */
        Integer blackRavenSensedHighlight = BlackRavenInstinctClientHooks.resolvePrioritySensedHighlight(target);
        if (blackRavenSensedHighlight != null) {
            cir.setReturnValue(blackRavenSensedHighlight);
            return;
        }

        if (context.hasConscience()) {
            if (context.conscienceDelegatesToNative()) {
                return;
            }
            // The keyless next-hit mark (blade / Dream axe) and the time-theft curse outline belong to an item or a
            // curse the viewer used, not to the killer instinct Conscience restricts, so they show for a Conscience
            // viewer too, ahead of the Conscience colour, with their own hiding rules (owner 2026-12-14). Only when
            // the mark is what Wathe's event would draw: a higher answer, such as a priority-100 skip() (the
            // uncamouflaged Stowaway behind a wall), still wins, as for the Party Animal's keyless outlines. Remilia's
            // sight of the Devil's Sister within 5 blocks is her own passive and goes the same way.
            // 免按键的下一击标记（义之剑 / 巨幕铁斧）与窃时诅咒描边属于观察者用过的物品或诅咒，而非善良所限制的杀手本能，
            // 因此善良观察者同样能看到，且先于善良颜色，并沿用它们各自的隐藏规则（所有者 2026-12-14）。仅当 Wathe 事件
            // 实际会画出该标记时才采用：更高的答复（例如优先级 100 的 skip()，墙后未伪装的偷渡者）仍然优先，与派对狂的
            // 免按键描边相同。蕾米莉亚能看到 5 格内的恶魔之妹是她自己的被动，同样走这里。
            Integer ownKeylessOutline = sparkdlc$winningKeylessMark(playerTarget,
                    LethalMarkClient.keylessColor(playerTarget), TimeTheftClientHighlight.keylessColor(playerTarget),
                    RemiliaSisterSight.keylessColor(playerTarget));
            if (ownKeylessOutline != null) {
                cir.setReturnValue(ownKeylessOutline);
                return;
            }
            // Bomb holders keep Bomber instinct visibility beyond Conscience's normal 10-block range.
            // 持弹者保留炸弹客本能可视，不受善良普通目标 10 格限制影响。
            boolean bombHolderIgnoresRange = context.isBomber()
                    && BomberPlayerComponent.KEY.get(playerTarget).hasBomb();
            boolean consciencePoisoner = context.isConsciencePoisoner();
            boolean normalPoisoned = consciencePoisoner && targetHasNormalPoison;
            boolean bluePoisoned = consciencePoisoner && targetHasBluePoison;
            boolean poisonedTargetIgnoresRange = ConsciencePoisonerService.poisonStateIgnoresConscienceRange(normalPoisoned, bluePoisoned);
            // A projecting Spirit Walker's body stays visible within the normal Conscience range, so projection is not an input.
            // 灵界行者出窍时留下的肉身在善良的正常范围内仍可被透视，因此出窍状态不作为输入。
            boolean shouldHighlight = EffectiveInstinctService.shouldConscienceInstinctHighlightTarget(
                    context.instinctEnabled(),
                    GameFunctions.isPlayerPlayingAndAlive(playerTarget),
                    GameFunctions.isPlayerSpectatingOrCreative(playerTarget),
                    playerTarget.isInvisible(),
                    viewer.squaredDistanceTo(playerTarget),
                    targetTraits.isLastStandPending(),
                    targetTraits.isKillerInstinctHidden(),
                    bombHolderIgnoresRange || poisonedTargetIgnoresRange
            );
            // Conscience hides the event's outlines, but a Party Animal's keyless helium and balloon outlines are its own
            // ability, so they still show wherever the Conscience outline does not.
            // 善良会隐藏事件给出的描边，但派对狂免按键的氦气与气球描边是其自身能力，因此在善良描边不显示的地方照常显示。
            Integer partyAnimalOutline = shouldHighlight
                    ? null
                    : PartyAnimalInstinctClientHooks.ownKeylessHighlight(context, playerTarget);
            cir.setReturnValue(shouldHighlight
                    ? (poisonedTargetIgnoresRange
                    ? ConsciencePoisonerService.poisonInstinctColor(normalPoisoned, bluePoisoned)
                    : (bombHolderIgnoresRange ? Noellesroles.BOMBER.color() : EffectiveTraitService.CONSCIENCE_COLOR))
                    : (partyAnimalOutline != null ? partyAnimalOutline : -1));
            return;
        }

        // Mirror NoellesRoles' Jester Moment skip before later always-on highlight events can expose the active Jester.
        // 在后续全局高亮事件暴露小丑前，同步 NoellesRoles 的小丑时刻跳过规则。
        if (EffectiveInstinctService.shouldSkipJesterMomentHighlight(
                context.role(),
                game.getRole(playerTarget),
                JesterPlayerComponent.KEY.get(playerTarget).inPsychoMode,
                viewer.getUuid().equals(playerTarget.getUuid())
        )) {
            cir.setReturnValue(-1);
            return;
        }

        if (!context.instinctEnabled()) {
            return;
        }
        if (!context.isEffectiveKiller()) {
            return;
        }
        // Sight-gated hides such as the Survival Master's reach an Impostor through the event, which it now asks as a
        // killer (sparkdlc$impostorAsksTheEventAsAKiller), so they are no longer mirrored here.
        // 生存大师等视线类隐藏现在经由事件作用于内鬼（内鬼以杀手身份询问事件，见 sparkdlc$impostorAsksTheEventAsAKiller），
        // 因此这里不再逐个同步。
        if (EffectiveInstinctService.isHiddenFromKillerInstinct(playerTarget)) {
            cir.setReturnValue(-1);
            return;
        }
        // 夏目安安's keyed task-mark pink beats the alignment and disguise fallbacks below (a Conscience killer she
        // marked would otherwise read civilian green), but only when it is what Wathe's event would draw, so every
        // skip() veto still hides the target.
        // 夏目安安按键显示的任务标记粉色优先于下方的阵营与伪装兜底色（否则她标记的善良杀手会显示为平民绿），但仅当 Wathe
        // 事件实际会画出它时才采用，因此所有 skip() 否决仍会隐藏目标。
        Integer taskMarkColor = NatsumeTaskMarkInstinctHooks.winningPink(viewer, playerTarget);
        if (taskMarkColor != null) {
            cir.setReturnValue(taskMarkColor);
            return;
        }
        // Commander: threats orange, the Commander grey, before the Morphling disguise colour.
        // 指挥官：威胁为橙色，指挥官为灰色，优先于变形者伪装颜色。
        Integer commanderColor = CommanderClient.instinctColor(viewer, playerTarget, game);
        if (commanderColor != null) {
            cir.setReturnValue(commanderColor);
            return;
        }
        // Remilia's Servant in its own role colour, so the killers can tell a servant from a fellow killer (owner
        // 2026-12-14). A servant viewer's wrapper still repaints it in the passenger green.
        // 大小姐的仆从显示为它自己的职业色，让杀手分得清仆从和同伙杀手（所有者 2026-12-14）。仆从观察者的包装仍会把它改画成乘客绿。
        Integer servantColor = RemiliaServantInstinctRules.killerInstinctColor(viewer, playerTarget, game);
        if (servantColor != null) {
            cir.setReturnValue(servantColor);
            return;
        }
        Integer morphlingColor = sparkdlc$conscienceMorphlingDisguiseColor(playerTarget, game, morphling);
        if (morphlingColor != null) {
            cir.setReturnValue(morphlingColor);
            return;
        }
        if (EffectiveInstinctService.isImpostorVisibleToInstinct(playerTarget)) {
            cir.setReturnValue(EffectiveInstinctService.IMPOSTOR_INSTINCT_COLOR);
        } else if (EffectiveInstinctService.isConscienceVisibleToInstinct(playerTarget)) {
            cir.setReturnValue(EffectiveInstinctService.CIVILIAN_INSTINCT_COLOR);
        } else {
            // Answering here skips the Coroner disguise event, so mirror it.
            // 这里提前返回会跳过验尸官伪装事件，因此同步其判定。
            Integer coronerDisguiseColor = CoronerClientHooks.resolveKillerDisguiseInstinctColor(playerTarget);
            if (coronerDisguiseColor != null) {
                cir.setReturnValue(coronerDisguiseColor);
                return;
            }
            // An Impostor's ordinary targets are left to the event and Wathe's native killer colours (see above).
            // 内鬼的普通目标交给事件与 Wathe 原生杀手颜色（见上方）。
            if (PartyAnimalInstinctClientHooks.ownKeylessHighlight(context, playerTarget) != null) {
                // The helium and balloon outlines are keyless overlays; while the key is held the instinct colour wins.
                // 氦气与气球描边是免按键叠加层；按住本能键时以本能颜色为准。
                cir.setReturnValue(PartyAnimalInstinctClientHooks.nativeKillerInstinctColor(context, playerTarget));
            }
        }
    }

    /**
     * The keyless mark colour Wathe's event would actually draw on {@code target}: one of {@code first} /
     * {@code second} / {@code third} (each the mark's own answer, or null), and only when the event's winning verdict is that keyless
     * colour, so a higher answer (a skip() veto, a keyed outline while the key is held) still wins.
     * Wathe 事件实际会在目标上画出的免按键标记颜色：{@code first} / {@code second} / {@code third} 之一（各为该标记自身的答复或 null），且仅当
     * 事件的胜出裁决正是该免按键颜色时才返回，因此更高的答复（skip() 否决、按键时的按键描边）仍然优先。
     */
    private static Integer sparkdlc$winningKeylessMark(PlayerEntity target, Integer first, Integer second,
                                                        Integer third) {
        if (first == null && second == null && third == null) {
            return null;
        }
        GetInstinctHighlight.HighlightResult verdict = GetInstinctHighlight.EVENT.invoker().getHighlight(target);
        if (verdict == null || verdict.isSkip() || verdict.requiresKeybind() || verdict.color() == -1) {
            return null;
        }
        int color = verdict.color();
        return (first != null && first == color) || (second != null && second == color)
                || (third != null && third == color) ? color : null;
    }

    /**
     * Items, notes, bodies and other non-player entities: every player-only branch above is skipped, and the spectator
     * Last Stand bypass never colours a non-player, so only the Black Raven answer and Conscience's hide remain.
     * 物品、纸条、尸体等非玩家实体：上方所有仅针对玩家的分支都会跳过，旁观背水一战放行也从不为非玩家着色，
     * 因此只剩黑羽鸦的结果与善良的隐藏。
     */
    private static void sparkdlc$nonPlayerInstinctHighlight(
            InstinctViewerContext context,
            Entity target,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (context.canSeeSpectatorInformation()) {
            return;
        }
        Integer blackRavenSensedHighlight = BlackRavenInstinctClientHooks.resolvePrioritySensedHighlight(target);
        if (blackRavenSensedHighlight != null) {
            cir.setReturnValue(blackRavenSensedHighlight);
            return;
        }
        if (context.hasConscience() && !context.conscienceDelegatesToNative()) {
            cir.setReturnValue(-1);
        }
    }

    private static Integer sparkdlc$conscienceMorphlingDisguiseColor(
            PlayerEntity target,
            GameWorldComponent game,
            MorphlingPlayerComponent morphling
    ) {
        UUID disguise = morphling.disguise;
        if (!EffectiveInstinctService.shouldUseConscienceMorphlingDisguiseInstinct(
                EffectiveInstinctService.isConscienceVisibleToInstinct(target),
                game.isRole(target, Noellesroles.MORPHLING),
                morphling.corpseMode,
                morphling.getMorphTicks() > 0,
                disguise != null
        )) {
            return null;
        }

        Role disguiseRole = game.getRole(disguise);
        if (disguiseRole == null) {
            return null;
        }

        PlayerEntity disguisePlayer = target.getWorld().getPlayerByUuid(disguise);
        return EffectiveInstinctService.effectiveKillerInstinctColor(
                disguiseRole,
                disguisePlayer != null && EffectiveInstinctService.isConscienceVisibleToInstinct(disguisePlayer),
                disguisePlayer != null && EffectiveInstinctService.isImpostorVisibleToInstinct(disguisePlayer)
        );
    }
}
