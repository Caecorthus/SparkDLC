package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.compat.wathe.WathePsychoArmourCompat;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendWinService;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithRoleAnnouncementService;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.ClearTitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.effect.WhiskeyShieldEffect;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DualFacedService {
    /**
     * The Two-Faced curtain shield as a protection (a shield). Not saved, not on the wire.
     * 双面怜人谢幕护盾作为一项保护（护盾）。不保存，也不上线路。
     */
    public static final Identifier CURTAIN_SHIELD_PROTECTION = SparkDLC.id("curtain_shield");

    private static final Identifier OATH_DEATH = SparkDLC.id("shadow_oath_death");
    private static final Identifier ANGER_SPENT = SparkDLC.id("anger_spent");
    /**
     * Stable contract: this role's win listener runs in this phase of Wathe's first-non-null
     * {@code CheckWinCondition}, before the Fiend Moment (and so before the Soul Moment, Koko, the Criminal Reasoner
     * and every default-phase win), inside the Stowaway win scope. It answers only for this role's own endgames (see
     * {@link #checkWin}); otherwise it returns {@code null} and every other win condition settles normally.
     * 稳定契约：本职业的胜负监听器运行于 Wathe「首个非 null 生效」的 {@code CheckWinCondition} 的这一阶段，排在魔人时刻之前
     * （因而也在亡魂时刻、可可、犯罪推理者与所有默认阶段胜利之前）。它处于偷渡客胜负作用域内，只回答本职业自己的终局（见
     * {@link #checkWin}）；否则返回 {@code null}，其他所有胜利条件照常结算。
     */
    public static final Identifier WIN_PHASE = SparkDLC.id("dual_faced_win");

    private DualFacedService() {}

    public static void register() {
        DualFacedWeapons.register();
        DualFacedDancer.register();
        SparkTraitsApi.registerTerminalDeathReason(OATH_DEATH);
        SparkTraitsApi.registerTerminalDeathReason(ANGER_SPENT);
        FeigningVictims.registerFeignPiercingReason(OATH_DEATH);
        FeigningVictims.registerFeignPiercingReason(ANGER_SPENT);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            DualFacedRound.KEY.get(world).reset(game.getAllPlayers().size());
            if (world instanceof ServerWorld) DualFacedRound.KEY.sync(world);
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            DualFacedRound round = DualFacedRound.KEY.get(world);
            round.reset(0);
            if (world instanceof ServerWorld) DualFacedRound.KEY.sync(world);
        });
        KillPlayer.AFTER.register(DualFacedService::afterDeath);
        CheckWinCondition.EVENT.addPhaseOrdering(WIN_PHASE, FiendWinService.PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(WIN_PHASE, Event.DEFAULT_PHASE);
        CheckWinCondition.EVENT.register(WIN_PHASE, DualFacedService::checkWin);
        // Deferred so Wathe's own join handling (spawn, spectator teleport) has run first.
        // 延后执行，先让 Wathe 自己的加入处理（出生点、旁观传送）完成。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.player;
            server.execute(() -> onJoin(player));
        });
        ServerTickEvents.END_WORLD_TICK.register(DualFacedMusic::tick);
        ServerTickEvents.END_WORLD_TICK.register(DualFacedService::tick);
    }

    public static @Nullable UUID partner(ServerPlayerEntity player) {
        return DualFacedPair.partner(player);
    }

    public static @Nullable UUID revengeTarget(ServerPlayerEntity player) {
        return DualFacedRound.KEY.get(player.getServerWorld()).avengers.get(player.getUuid());
    }

    public static void onTasksComplete(ServerPlayerEntity player) {
        give(player, DualFacedWeapons.undecidedKnife());
        DualFacedMusic.bell(player.getServerWorld());
    }

    public static void onOath(ServerPlayerEntity proposer, ServerPlayerEntity accepter) {
        ServerWorld world = proposer.getServerWorld();
        DualFacedRound round = DualFacedRound.KEY.get(world);
        if (round.phase != DualFacedRound.Phase.UNBOUND) return;
        round.gun = proposer.getUuid();
        round.blade = accepter.getUuid();
        round.phase = DualFacedRound.Phase.OATH;
        changeRole(proposer, DualFacedRoles.GUN);
        changeRole(accepter, DualFacedRoles.BLADE);
        give(proposer, DualFacedWeapons.oathGun());
        give(accepter, DualFacedWeapons.oathBlade());
    }

    private static void afterDeath(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        ServerWorld world = victim.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return;
        DualFacedRound round = DualFacedRound.KEY.get(world);
        UUID victimId = victim.getUuid();
        round.pendingDeaths.remove(victimId);
        if (round.dancers.remove(victimId) && round.dancers.isEmpty()) {
            round.entranceTime = -1;
            DualFacedRound.KEY.sync(world);
        }
        if (DancerFeignService.isExecuting(victim)) return;
        if (round.isBound(victimId)) {
            // The partner's own synchronous AFTER sees this victim already dead and changes nothing; the pair is
            // cleared only after the linked death has been settled.
            // 搭档的同步 AFTER 会看到本受害者已死而不做任何事；连带死亡落定后才清除这对搭档。
            killLinked(world, game, round, victimId.equals(round.gun) ? round.blade : round.gun, OATH_DEATH);
            round.endOath();
            DualFacedRound.KEY.sync(world);
            return;
        }
        UUID responsible = JudgeKillAttribution.committedResponsible(victim);
        if (responsible == null && killer != null) responsible = killer.getUuid();
        if (round.isBound(responsible) && !victimId.equals(responsible)) round.kills++;
        round.avengers.remove(victimId);
        List<UUID> avenged = new ArrayList<>();
        for (Map.Entry<UUID, UUID> hunt : round.avengers.entrySet()) {
            if (victimId.equals(hunt.getValue())) avenged.add(hunt.getKey());
        }
        for (UUID avengerId : avenged) {
            round.avengers.remove(avengerId);
            ServerPlayerEntity avenger = living(world, avengerId);
            if (avengerId.equals(responsible)) {
                if (avenger != null) becomeDancer(avenger);
            } else {
                killLinked(world, game, round, avengerId, ANGER_SPENT);
            }
        }
        if (hasRole(game, victimId, DualFacedRoles.INITIAL)) onPartnerDeath(world, game, round, victim, responsible);
        if (round.phase == DualFacedRound.Phase.OATH) advancePhase(world, game, round);
    }

    /** The undecided pair: betrayal makes a Lone Dancer; an outsider's kill makes an avenger; a death nobody else
     * caused (fall, unattributed poison, sabotage, leaving, the partner's own hand) spends the survivor's anger.
     * 未决的一对：背叛者成为独舞者；外人击杀使幸存者成为复仇者；无人负责的死亡（坠落、无归属的毒、破坏、离开、搭档自己
     * 动手）使幸存者愤怒平息。 */
    private static void onPartnerDeath(ServerWorld world, GameWorldComponent game, DualFacedRound round,
                                       ServerPlayerEntity victim, @Nullable UUID responsible) {
        UUID survivorId = partner(victim);
        if (survivorId == null || !hasRole(game, survivorId, DualFacedRoles.INITIAL)
                || game.isPlayerDead(survivorId)) return;
        if (survivorId.equals(responsible)) {
            ServerPlayerEntity survivor = living(world, survivorId);
            if (survivor != null) becomeDancer(survivor);
        } else if (responsible == null || responsible.equals(victim.getUuid())) {
            killLinked(world, game, round, survivorId, ANGER_SPENT);
        } else if (!hasRole(game, responsible, DualFacedRoles.INITIAL)) {
            ServerPlayerEntity survivor = living(world, survivorId);
            if (survivor == null) {
                killLinked(world, game, round, survivorId, ANGER_SPENT);
                return;
            }
            round.avengers.put(survivorId, responsible);
            changeRole(survivor, DualFacedRoles.AVENGER);
            give(survivor, DualFacedWeapons.revengeKnife());
            ServerPlayerEntity target = world.getServer().getPlayerManager().getPlayer(responsible);
            if (target != null) survivor.sendMessage(
                    Text.translatable("message.sparkdlc.dual_faced.revenge_target", target.getDisplayName()), true);
            if (targetGone(world, game, responsible)) {
                round.avengers.remove(survivorId);
                killLinked(world, game, round, survivorId, ANGER_SPENT);
            }
        }
    }

    /** A revenge target who is dead, out of the round or no longer in this world can never fall to the avenger.
     * 已死、已离开本局或不在本世界的复仇对象，再也不可能死于复仇者之手。 */
    private static boolean targetGone(ServerWorld world, GameWorldComponent game, UUID target) {
        return game.isPlayerDead(target) || !game.hasAnyRole(target) || world.getPlayerByUuid(target) == null;
    }

    /** Catches a revenge target who left without a death event (a disconnect whose ESCAPED kill was vetoed, a removed
     * role). / 捕获没有死亡事件就离开的复仇对象（断线的 ESCAPED 击杀被否决、身份被移除）。 */
    static void tick(ServerWorld world) {
        DualFacedRound round = DualFacedRound.KEY.get(world);
        if (round.avengers.isEmpty()) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return;
        for (Map.Entry<UUID, UUID> hunt : List.copyOf(round.avengers.entrySet())) {
            if (!targetGone(world, game, hunt.getValue())) continue;
            round.avengers.remove(hunt.getKey());
            killLinked(world, game, round, hunt.getKey(), ANGER_SPENT);
        }
    }

    /** A linked death never misses: an offline player owes it until they rejoin this round.
     * 连带死亡不会落空：离线玩家会在重新加入本局时补上。 */
    private static void killLinked(ServerWorld world, GameWorldComponent game, DualFacedRound round,
                                   @Nullable UUID id, Identifier reason) {
        if (id == null || !game.hasAnyRole(id) || game.isPlayerDead(id)) return;
        if (world.getPlayerByUuid(id) instanceof ServerPlayerEntity player) {
            DancerFeignService.forceDeath(player, null, reason);
        } else {
            round.pendingDeaths.put(id, reason);
        }
    }

    static void onJoin(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        DualFacedRound round = DualFacedRound.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return;
        Identifier owed = round.pendingDeaths.remove(player.getUuid());
        if (owed != null && game.hasAnyRole(player.getUuid()) && !game.isPlayerDead(player.getUuid())) {
            DancerFeignService.forceDeath(player, null, owed);
        }
    }

    static boolean hasRole(GameWorldComponent game, UUID player, Identifier id) {
        return DualFacedRoles.is(game.getRole(player), id);
    }

    private static @Nullable ServerPlayerEntity living(ServerWorld world, @Nullable UUID id) {
        if (id == null || !(world.getPlayerByUuid(id) instanceof ServerPlayerEntity player)) return null;
        return GameFunctions.isPlayerPlayingAndAlive(player) ? player : null;
    }

    private static void becomeDancer(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        DualFacedRound round = DualFacedRound.KEY.get(world);
        round.dancers.add(player.getUuid());
        round.entranceTime = world.getTime();
        changeRole(player, DualFacedRoles.DANCER);
        give(player, DualFacedWeapons.dancerGun());
        give(player, DualFacedWeapons.dancerBlade());
        give(player, WatheItems.CROWBAR.getDefaultStack());
        IronManPlayerComponent.KEY.get(player).applyBuff();
        WhiskeyShieldEffect.addShieldLayer(player, StatusEffectInstance.INFINITE);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, StatusEffectInstance.INFINITE, 1));
        DualFacedMusic.bell(world);
        DualFacedDancer.enter(player);
        DualFacedRound.KEY.sync(world);
    }

    private static void changeRole(ServerPlayerEntity player, Identifier id) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        clearSpecialWeapons(player);
        game.addRole(player, DualFacedRoles.resolve(id));
        game.sync();
        WraithRoleAnnouncementService.announceCurrentRole(player);
    }

    private static void clearSpecialWeapons(ServerPlayerEntity player) {
        player.getInventory().remove(DualFacedWeapons::isMarked, -1, player.getInventory());
    }

    private static void give(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().offerOrDrop(stack);
    }

    private static void advancePhase(ServerWorld world, GameWorldComponent game, DualFacedRound round) {
        ServerPlayerEntity gun = living(world, round.gun);
        ServerPlayerEntity blade = living(world, round.blade);
        if (gun == null || blade == null) return;
        boolean civiliansAlive = false, killersAlive = false;
        for (ServerPlayerEntity other : world.getPlayers()) {
            if (!GameFunctions.isPlayerPlayingAndAlive(other) || round.isBound(other.getUuid())
                    || SettlementExclusions.isExcluded(game, other.getUuid())) continue;
            Role role = game.getRole(other);
            civiliansAlive |= SparkTraitsApi.isEffectiveCivilian(role, other);
            killersAlive |= SparkTraitsApi.isEffectiveKiller(role, other);
        }
        round.phase = DualFacedRound.nextPhase(round.entrants, round.kills, civiliansAlive, killersAlive);
        if (round.phase == DualFacedRound.Phase.OATH) return;
        boolean curtain = round.phase == DualFacedRound.Phase.CURTAIN;
        if (curtain) {
            round.gunShield = round.bladeShield = true;
            give(gun, DualFacedWeapons.oathBlade());
            give(blade, DualFacedWeapons.oathGun());
        }
        for (ServerPlayerEntity member : List.of(gun, blade)) {
            if (!curtain) {
                member.getInventory().clear();
                member.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
                member.playerScreenHandler.setCursorStack(ItemStack.EMPTY);
                var crafting = member.playerScreenHandler.getCraftingInput();
                crafting.clear();
                member.playerScreenHandler.onContentChanged(crafting);
                member.currentScreenHandler.sendContentUpdates();
                give(member, WatheItems.DERRINGER.getDefaultStack());
                give(member, WatheItems.KNIFE.getDefaultStack());
            }
            give(member, WatheItems.CROWBAR.getDefaultStack());
            member.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED,
                    StatusEffectInstance.INFINITE, curtain ? 1 : 0));
        }
        Text phaseName = Text.translatable(curtain ? "message.sparkdlc.dual_faced.curtain" : "message.sparkdlc.dual_faced.harvest")
                .styled(style -> style.withColor(curtain ? 0xC489B9 : 0xD28B38).withBold(true));
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.networkHandler == null) continue;
            player.networkHandler.sendPacket(new ClearTitleS2CPacket(false));
            player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 100, 10));
            player.networkHandler.sendPacket(new TitleS2CPacket(phaseName));
        }
        DualFacedRound.KEY.sync(world);
    }

    /** This role's own endgames. A dancer's finish stops the round itself, so it answers with a block that only keeps
     * later listeners from acting on the stopped round; a living dancer otherwise holds up nobody (owner 2026-12-01).
     * The sworn pair's curtain or harvest is its designed endgame: while both members live and anyone the settlement
     * counts is still alive, it blocks every other win except TIME; with only the pair left, the pair wins. Outside
     * these, {@code null} lets every other win settle normally.
     * 本职业自己的终局。独舞者终幕会自行结束本局，因此返回阻断，仅为防止后续监听器再处理已结束的对局；除此之外存活的
     * 独舞者不拖住任何人（所有者 2026-12-01）。影誓搭档的谢幕或收割是设计好的终局：两人都存活且仍有结算计入的玩家存活时，
     * 阻断除时间耗尽外的所有其他胜利；只剩这对搭档时，搭档获胜。其余情况返回 {@code null}，其他胜利照常结算。 */
    public static @Nullable CheckWinCondition.WinResult checkWin(ServerWorld world, GameWorldComponent game,
                                                                  GameFunctions.WinStatus status) {
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return null;
        CheckWinCondition.WinResult dancer = DualFacedDancer.checkWin(world, game, status);
        if (dancer != null) return dancer;
        DualFacedRound round = DualFacedRound.KEY.get(world);
        if (round.phase == DualFacedRound.Phase.UNBOUND || status == GameFunctions.WinStatus.TIME) return null;
        if (round.phase == DualFacedRound.Phase.OATH) advancePhase(world, game, round);
        if (round.phase == DualFacedRound.Phase.OATH) return null;
        ServerPlayerEntity gun = living(world, round.gun);
        ServerPlayerEntity blade = living(world, round.blade);
        if (gun == null || blade == null) return null;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (GameFunctions.isPlayerPlayingAndAlive(player) && !round.isBound(player.getUuid())
                    && !SettlementExclusions.isExcluded(game, player.getUuid())) return CheckWinCondition.WinResult.block();
        }
        return CheckWinCondition.WinResult.neutralWin(gun, List.of(blade));
    }

    /**
     * Registers the curtain shield as a protection ({@link #answerCurtainHit}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把谢幕护盾注册为一项保护（{@link #answerCurtainHit}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其在
     * 顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(CURTAIN_SHIELD_PROTECTION, DualFacedService::answerCurtainHit);
    }

    /**
     * The curtain shield's answer to an attack, the same in both damage modes, any attack whatever its size (owner
     * 2026-11-30: a shield takes one whole attack): a layer asked at Wathe's psycho-armour step, like the Otherworld
     * shield, whose kill hook sits at the same step ({@code WathePsychoArmourCompat.answerAtStep}): an attack that
     * passes the step (forced, the Ceremonial Sword, a reason that pierces the psycho armour) passes it unspent;
     * otherwise {@code absorbed} once the member's shield is spent, which a piercing attack gets through, the Dream's
     * brewed strength included (owner ruling 4, 2026-12-03, in classic mode too); {@code blocked} for the AXMC's round,
     * whose kill the curtain hook always cancelled without asking its pierce budget. In classic mode its hook
     * ({@code GameFunctionsCurtainShieldMixin}) asks it through {@code ClassicProtection}.
     * 谢幕护盾对一次攻击的答复，两种伤害模式相同，任何攻击，无论大小（所有者 2026-11-30：护盾承受一整次攻击）：与里世界护盾一样是在
     * Wathe 疯魔护甲结算点被询问的一层，两者的击杀钩子位于同一结算点（{@code WathePsychoArmourCompat.answerAtStep}）：通过该结算点的
     * 攻击（强制、仪礼剑、穿透疯魔护甲的死因）不消耗地通过；否则消耗该成员的护盾后答复 {@code absorbed}，带穿透的攻击可以穿过它，
     * 巨幕的药水力量也是如此（所有者 2026-12-03 裁决 4，原模式下亦然）；AXMC 子弹答复 {@code blocked}，谢幕钩子取消其击杀时一向不
     * 询问其穿透额度。原模式下其钩子（{@code GameFunctionsCurtainShieldMixin}）经 {@code ClassicProtection} 询问它。
     */
    static ProtectionAnswer answerCurtainHit(Attack attack) {
        return WathePsychoArmourCompat.answerAtStep(attack,
                () -> absorbCurtainHit(attack.victim(), attack.killer(), attack.deathReason()), true);
    }

    /**
     * Spends the member's curtain shield, with Wathe's psycho-armour sound and record; false, spending nothing, without
     * it. What the shield's rule ({@link #answerCurtainHit}) spends; the step's force and pierce gate is the rule's.
     * 消耗该成员的谢幕护盾，并播放 Wathe 疯魔护甲音效与记录；没有护盾时不消耗任何东西，返回 false。即护盾规则
     * （{@link #answerCurtainHit}）所消耗的；结算点的强制与穿甲判定由规则负责。
     */
    static boolean absorbCurtainHit(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        DualFacedRound round = DualFacedRound.KEY.get(victim.getServerWorld());
        if (!round.consumeShield(victim.getUuid())) return false;
        victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.MASTER, 5F, 1F);
        var event = GameRecordManager.event(GameRecordTypes.SHIELD_BLOCKED).actor(victim)
                .put("source", "wathe:psycho_mode").put("death_reason", reason.toString()).putInt("armour_remaining", 0);
        if (killer != null) event.target(killer);
        event.record();
        return true;
    }
}
