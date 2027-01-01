/*
 * Derived from StarRailExpress RivalBladesRole (onRivalDefeated, useJiaoZheng, handleChooseFaction, sendFactionCounts)
 * at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeAreas;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesOpenFactionS2CPayload;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithRoleAnnouncementService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.tablet.TabletItemLookup;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The duel's winner: the aftermath of a won duel (spec §8.2, with the owner's single winner shield), the faction pick
 * (§8.4: non-killer +1 shield, killer a real Killer with 150 coins) and 「角争」 (§8.3).
 * 决斗胜者：赢下决斗后的后续（规格 §8.2，附所有者定下的一层胜者护盾）、阵营选择（§8.4：杀手以外 +1 层护盾，杀手则真正成为
 * 杀手并获得 150 金币）与「角争」（§8.3）。
 */
public final class RivalDuelVictory {
    /** Replay cause of the killer choice's role change. / 选择杀手阵营时身份变更的回放原因。 */
    public static final Identifier KILLER_CHOICE_CAUSE = SparkDLC.id("rival_blades_killer");
    public static final String VICTORY_DIRECT_KEY = "message.sparkdlc.rival_blades.victory.direct";
    public static final String VICTORY_INDIRECT_KEY = "message.sparkdlc.rival_blades.victory.indirect";
    public static final String CHOSE_KEY_PREFIX = "message.sparkdlc.rival_blades.chose_";
    public static final String JIAO_ZHENG_USED_KEY = "message.sparkdlc.rival_blades.jiao_zheng.used";
    public static final String JIAO_ZHENG_REFUSED_KEY = "message.sparkdlc.rival_blades.jiao_zheng.refused";
    public static final String JIAO_ZHENG_COOLDOWN_KEY = "message.sparkdlc.rival_blades.jiao_zheng.cooldown";

    private RivalDuelVictory() {
    }

    /**
     * Server: {@code winner} won its duel ({@code directKill}: it killed the rival itself). Only from DUELING: combat
     * state and the attack-speed bonus gone, the inventory cleared down to a blank longblade and the tablet, one shield,
     * the glow off, the pool back to normal (the duel no longer covers it), phase WON_PENDING; a title, a chat line and
     * the victory cue to everyone, and the faction screen opened.
     * 服务端：{@code winner} 赢下了决斗（{@code directKill}：亲手杀死宿敌）。仅从 DUELING 开始：战斗状态与攻速加成移除，物品栏清空
     * 只留一把白板长刀与平板，一层护盾，取消发光，血量池恢复正常（决斗不再覆盖他），阶段变为 WON_PENDING；向所有人发送标题、聊天消息与
     * 胜利提示，并打开阵营界面。
     */
    public static void declareWinner(ServerWorld world, ServerPlayerEntity winner, boolean directKill,
                                     @Nullable Vec3d loserPos) {
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
        Duellist row = duel.get(winner.getUuid());
        if (row == null || !row.dueling()) {
            return;
        }
        duel.put(row.withPhase(Phase.WON_PENDING));
        duel.sync();
        RivalBladesPresentation.refreshTracking(winner);
        RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(winner);
        state.clearCombat();
        state.setShields(RivalBladesRules.WINNER_SHIELDS);
        state.sync();
        RivalDuelClock.clearAttackSpeed(winner);
        equipWinner(winner);

        // The title itself is the client's victory overlay (RivalBladesPresentation.victory): no MomentTitle on top.
        // 标题本身由客户端的胜利画面显示（RivalBladesPresentation.victory）：不再叠加 MomentTitle。
        Text name = winner.getDisplayName();
        Text line = Text.translatable(directKill ? VICTORY_DIRECT_KEY : VICTORY_INDIRECT_KEY, name)
                .withColor(RivalBladesRules.GOLD);
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            viewer.sendMessage(line, false);
            viewer.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 0.75F, 1.0F);
        }
        // Particles, sounds, the victory cue to everyone and the winner's fireworks. / 粒子、音效、向所有人的胜利提示与胜者礼花。
        RivalBladesPresentation.victory(world, winner, loserPos, RivalBladesRules.sideColor(row.side(), false));
        sendFactionScreen(winner, true);
    }

    private static void equipWinner(ServerPlayerEntity winner) {
        winner.getInventory().clear();
        RivalDuelService.giveLongblade(winner, RivalLongbladeItem.createBlank());
        // The tablet is not the duel's gear: it survives the clear, so the winner has one from the win on
        // (owner 2026-12-12, "胜出后没有平板电脑"), not only after the pick.
        // 平板不是决斗装备：清空后补回，胜者从胜出起就有平板（所有者 2026-12-12，“胜出后没有平板电脑”），而不只在选定阵营之后。
        restoreTablet(winner);
        winner.removeStatusEffect(StatusEffects.GLOWING);
        winner.extinguish();
        // What he threw at his rival must not go on to touch anyone else. / 他投向宿敌的东西不能继续影响其他人。
        AreaGrenadeAreas.closeAreasOf(winner.getServerWorld(), winner.getUuid());
        BodyHealthComponent.KEY.get(winner).restoreAll();
    }

    /**
     * Server: the faction screen's counts to a pending winner; {@code open} opens it, otherwise only refreshes it.
     * 服务端：向待选择的胜者发送阵营界面的人数；{@code open} 时打开界面，否则只刷新。
     */
    static void sendFactionScreen(ServerPlayerEntity winner, boolean open) {
        int[] counts = RivalBladesFactions.livingCounts(winner.getServerWorld(), winner);
        ServerPlayNetworking.send(winner, new RivalBladesOpenFactionS2CPayload(counts[0], counts[1], counts[2], open));
    }

    /** A pending winner, alive in a running round, still the role. / 待选择、在进行中的对局中存活且仍是该职业的胜者。 */
    private static boolean pendingWinner(ServerPlayerEntity player) {
        Duellist row = RivalDuelWorldComponent.entry(player);
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return row != null && row.phase() == Phase.WON_PENDING
                && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && game.getRole(player) == SparkDlcRoles.rivalBlades();
    }

    /**
     * Server: a pending winner's pick (spec §8.4). Non-killer picks add a shield; KILLER makes him a real Wathe
     * Killer (Schrödinger's Cat role-change steps) with {@link RivalBladesRules#KILLER_CHOICE_COINS} coins. NONE, or
     * anyone not pending, is refused. No timeout: a winner who never picks wins nothing.
     * 服务端：待选择胜者的选择（规格 §8.4）。除杀手外都加一层护盾；杀手则让他真正成为 Wathe 杀手（薛定谔之猫的身份变更步骤），
     * 并给 {@link RivalBladesRules#KILLER_CHOICE_COINS} 金币。NONE 或不处于待选择状态者被拒绝。没有时限：始终不选的胜者什么也赢不到。
     */
    public static void chooseFaction(ServerPlayerEntity player, Choice choice) {
        if (choice == null || choice == Choice.NONE || !pendingWinner(player)) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
        Duellist row = duel.get(player.getUuid());
        if (choice == Choice.KILLER && !becomeKiller(player)) {
            return;
        }
        duel.put(row.withChoice(choice).withPhase(Phase.WON_DECIDED));
        duel.sync();
        if (choice != Choice.KILLER) {
            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(player);
            state.setShields(state.shields() + RivalBladesRules.CHOICE_BONUS_SHIELDS);
            state.sync();
        }
        RivalDuelService.giveLongblade(player, RivalLongbladeItem.createBlank());
        // The win already gave the tablet back; one lost while pending comes back here, and the new side's channels
        // are synced. / 胜出时已补回平板；待选择期间丢失的在此补回，并同步新阵营的频道。
        restoreTablet(player);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, RivalBladesRules.CHOICE_ESCAPE_TICKS,
                RivalBladesRules.CHOICE_SPEED_AMPLIFIER, false, false, true));
        SparkTraitsApi.grantEscapeWindow(player, RivalBladesRules.CHOICE_ESCAPE_TICKS);
        Formatting color = choice == Choice.KILLER ? Formatting.RED : Formatting.GREEN;
        Text line = Text.translatable(CHOSE_KEY_PREFIX + choice.keySuffix(), player.getDisplayName()).formatted(color);
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            viewer.sendMessage(line, false);
            viewer.playSoundToPlayer(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
    }

    /**
     * The killer choice: the role written under the replay cause, {@code RoleAssigned}, the shop rebuilt with the
     * balance set to the choice's coins, ineligible traits swapped, the new role announced. False when a role guard
     * refused it. / 杀手选择：在回放原因下写入身份、触发 {@code RoleAssigned}、按该选择的金币设置余额并重建商店、替换不合资格的
     * 词条、公告新身份。职业守卫拒绝时返回 false。
     */
    private static boolean becomeKiller(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        Role killer = WatheRoles.KILLER;
        SparkReplayApi.withRoleChangeCause(KILLER_CHOICE_CAUSE, (UUID) null, () -> game.addRole(player, killer));
        if (game.getRole(player) != killer) {
            SparkDLC.LOGGER.warn("Rival Blades winner {} could not become a Killer", player.getUuid());
            return false;
        }
        try {
            RoleAssigned.EVENT.invoker().assignRole(player, killer);
        } catch (RuntimeException exception) {
            // The role is committed: log the listener failure, never undo. / 身份已提交：记录监听器故障，绝不撤销。
            SparkDLC.LOGGER.error("Rival Blades killer choice committed but a role-assignment listener failed for {}",
                    player.getUuid(), exception);
        }
        equipKiller(player, game);
        WraithRoleAnnouncementService.announceCurrentRole(player);
        return true;
    }

    private static void equipKiller(ServerPlayerEntity player, GameWorldComponent game) {
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        shop.setBalance(RivalBladesRules.KILLER_CHOICE_COINS);
        shop.initializeShop(ShopUtils.getShopEntriesForPlayer(player));
        game.sync();
        shop.sync();
        SparkTraitsApi.replaceTraitsIneligibleForCurrentRole(player, (lost, gained) -> {
        });
        StaticRopeService.grantStarterAscender(player, game);
    }

    /** The world keeps the result. Do not replay the victory, refill shields or renew the escape window.
     * 决斗结果保留在世界里。回溯时不重复宣告胜利、补盾或刷新脱险时间。 */
    public static void reconcileAfterRewind(ServerPlayerEntity player, boolean wasDueling, boolean choseKiller) {
        Duellist row = RivalDuelWorldComponent.entry(player);
        if (wasDueling && row != null && !row.dueling()) {
            equipWinner(player);
        }
        if (choseKiller) {
            equipKiller(player, GameWorldComponent.KEY.get(player.getWorld()));
        }
    }

    /**
     * One tablet back to a winner who carries none, then his tablet view synced. The round grant is already settled
     * ({@code TabletShopService} never grants twice), so the win restores it here.
     * 给身上没有平板的胜者补回一台，然后同步其平板界面。本局的平板发放早已结算（{@code TabletShopService} 不会再发），因此由胜出在此补回。
     */
    private static void restoreTablet(ServerPlayerEntity winner) {
        if (!TabletItemLookup.hasTabletAnywhere(winner)) {
            winner.giveItemStack(new ItemStack(SparkDlcItems.tablet()));
        }
        TabletStateService.syncTo(winner);
    }

    /** A pending winner reopens the faction screen. / 待选择的胜者重新打开阵营界面。 */
    public static void reopenFaction(ServerPlayerEntity player) {
        if (pendingWinner(player)) {
            sendFactionScreen(player, true);
        }
    }

    /**
     * 「角争」 (spec §8.3): any winner (pending or decided, whatever its side) makes eligible participants glow for
     * {@link RivalBladesRules#JIAO_ZHENG_GLOW_TICKS}; {@link RivalBladesRules#JIAO_ZHENG_COOLDOWN_TICKS} cooldown.
     * Refused while DUELING; the round, life, stuns, the Taotie, skill blocks and fear are checked as for any role skill.
     * Wathe still counts held spectators as alive; a mark would follow them out of the hold.
     * 「角争」（规格 §8.3）：任何胜者（待选择或已选择，不论阵营）让可受影响的参战者发光 {@link RivalBladesRules#JIAO_ZHENG_GLOW_TICKS}；
     * 冷却 {@link RivalBladesRules#JIAO_ZHENG_COOLDOWN_TICKS}。决斗中拒绝；对局、存活、眩晕、饕餮、技能封锁与恐惧照任何职业技能检查。
     * 临时旁观者在 Wathe 中仍算存活，发光会随他们回到场上。
     */
    public static void jiaoZheng(ServerPlayerEntity player) {
        Duellist row = RivalDuelWorldComponent.entry(player);
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (row == null || game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()) {
            return;
        }
        if (row.dueling()) {
            player.sendMessage(Text.translatable(JIAO_ZHENG_REFUSED_KEY).formatted(Formatting.RED), true);
            return;
        }
        if (NoellesTaotieSeekerBridge.isSwallowed(player) || ControlExpertStun.isStunned(player)
                || SparkTraitsApi.isRoleSkillBlocked(player)) {
            return;
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(player)) {
            return;
        }
        RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(player);
        long now = world.getTime();
        int cooldown = state.jiaoZhengCooldownRemaining(now);
        if (cooldown > 0) {
            player.sendMessage(Text.translatable(JIAO_ZHENG_COOLDOWN_KEY, TickTime.ceilSeconds(cooldown))
                    .formatted(Formatting.RED), true);
            return;
        }
        state.setJiaoZhengReadyTick(now + RivalBladesRules.JIAO_ZHENG_COOLDOWN_TICKS);
        state.sync();
        for (ServerPlayerEntity target : List.copyOf(world.getPlayers())) {
            if (RoundParticipants.CONNECTED_ROLE_HOLDER.test(target, game)
                    && !NoellesTaotieSeekerBridge.isSwallowed(target)
                    && SparkFactionApi.canAffectPlayer(player, target, RivalBladesRules.JIAO_ZHENG_SKILL_ID, game)) {
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING,
                        RivalBladesRules.JIAO_ZHENG_GLOW_TICKS, 0, false, false, true), player);
            }
        }
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_BELL_RESONATE,
                SoundCategory.PLAYERS, 1.3F, 1.15F);
        player.sendMessage(Text.translatable(JIAO_ZHENG_USED_KEY).formatted(Formatting.GOLD), true);
    }
}
