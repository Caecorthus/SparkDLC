package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesShieldLayersCompat;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRuntime;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanWinService;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendWinService;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoWinService;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.BlackoutEffect;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Lone Walker itself (StarRailExpress's Loose End): how a player becomes one ({@link #promote}), the kit and shield
 * layers that come with it, its permanent buffs, its instinct, its blackout immunity, its kill effects and its neutral
 * win. The Refugee trait
 * that revives a dead player into one lives in {@link RefugeeComponent} and {@code trait.global.RefugeeTrait};
 * its moment and the rewind in {@link LoneWalkerMomentManager}.
 * 孤行者本身（StarRailExpress 的亡命徒）：玩家如何成为孤行者（{@link #promote}）、随之而来的装备与护盾层、常驻增益、本能、
 * 停电免疫、击杀特效与中立胜利。把死去的玩家复活成孤行者的难民词条在 {@link RefugeeComponent} 与
 * {@code trait.global.RefugeeTrait}；时刻与回溯在 {@link LoneWalkerMomentManager}。
 */
public final class LoneWalkerService {
    /**
     * The win listener's phase on Wathe's first-non-null {@code CheckWinCondition}: after the Fiend Moment and the
     * Charon's Soul Moment (which suspend every other win while they run), after Koko's and the Criminal Reasoner's
     * solo wins (which nobody blocks), and before the default phase, where the killers', passengers' and faction wins
     * are settled (Wathe, NoellesRoles, {@code round.end.FactionWinService}).
     * 胜负监听器在 Wathe「首个非 null 生效」的 {@code CheckWinCondition} 上的阶段：排在魔人时刻与卡戎亡魂时刻之后（它们进行期间
     * 暂停其他一切胜利），可可与犯罪推理者的单人胜利之后（无人阻止它们），默认阶段之前——杀手、乘客与各阵营胜利在默认阶段结算
     * （Wathe、NoellesRoles、{@code round.end.FactionWinService}）。
     */
    public static final Identifier WIN_PHASE = SparkDLC.id("lone_walker_win");
    /** The same priority as the other role-wide instincts. / 与其他整局本能相同的优先级。 */
    private static final int INSTINCT_PRIORITY = 90;
    /** The traits that put their holder on another side. / 会让持有者改换阵营的词条。 */
    private static final List<Identifier> FACTION_TRAITS = List.of(TraitIds.CONSCIENCE, TraitIds.IMPOSTOR);

    private static boolean registered;

    private LoneWalkerService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, after the Rival Blades (owner 2026-12-08); its toggle there is the
        // Refugee trait's switch too (RefugeeTrait). / 在 listRoles 中列于【联动-残月】、对立双刃之后（所有者 2026-12-08）；
        // 那里的开关同时是难民词条的开关（RefugeeTrait）。
        RoleListCategories.assign(LoneWalkerRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        ServerTickEvents.END_WORLD_TICK.register(LoneWalkerService::refreshBuffs);
        CheckWinCondition.EVENT.addPhaseOrdering(FiendWinService.PHASE, WIN_PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(FerrymanWinService.PHASE, WIN_PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(KokoWinService.PHASE, WIN_PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(CriminalReasonerRuntime.WIN_PHASE, WIN_PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(WIN_PHASE, Event.DEFAULT_PHASE);
        CheckWinCondition.EVENT.register(WIN_PHASE, LoneWalkerService::checkWin);
        // An observer of finished kills (listed as bookkeeping in damage-parity.gradle): it never answers an attack.
        // 已完成击杀的观察者（在 damage-parity.gradle 中列为 bookkeeping）：从不应答攻击。
        KillPlayer.AFTER.register(LoneWalkerService::afterKill);
        // The Outlaw Gun reloads on its holder's kills, whoever holds it. / 亡命徒之枪在持有者击杀时补弹，无论谁持有。
        OutlawGunItem.registerReload();
        SparkFactionApi.registerInstinctPolicy(LoneWalkerService::instinct);
        BlackoutEffect.BEFORE.register(LoneWalkerService::beforeBlackoutEffect);
        // The one place the kit is handed over: promote() fires RoleAssigned, and so does any other way into the role.
        // 发放装备的唯一位置：promote() 会触发 RoleAssigned，任何其他进入该身份的方式也一样。
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer && LoneWalkerRules.isLoneWalker(role)) {
                leaveFormerFaction(serverPlayer);
                equip(serverPlayer);
            }
        });
    }

    /**
     * Turns {@code player} into the Lone Walker: the role, then Wathe's {@code RoleAssigned}, whose listener here hands
     * over the kit, the permanent buffs and the shield layers ({@link #equip}), once. Called by the Refugee revival.
     * 把 {@code player} 变成孤行者：先写入身份，再触发 Wathe 的 {@code RoleAssigned}，由这里的监听器发放装备、常驻增益与护盾层
     * （{@link #equip}），只发一次。由难民复活调用。
     */
    public static void promote(ServerWorld world, GameWorldComponent gameComponent, ServerPlayerEntity player) {
        Role role = SparkDlcRoleRegistry.loneWalker();
        gameComponent.addRole(player, role);
        gameComponent.sync();
        RoleAssigned.EVENT.invoker().assignRole(player, role);
    }

    /**
     * Owner 2026-12-15: "变成孤行者会强制刷掉善良（孤行者是独立阵营嘛）". Conscience, and Impostor for the same reason, end
     * with the old role, held still or only remembered from the life that ended; the other traits stay.
     * 所有者 2026-12-15：“变成孤行者会强制刷掉善良（孤行者是独立阵营嘛）”。善良以及同理的内鬼随旧身份一起结束，无论仍然持有还是只
     * 留在已结束的那条命的记录里；其他词条保留。
     */
    private static void leaveFormerFaction(ServerPlayerEntity player) {
        List<Identifier> active = new ArrayList<>(SparkTraitsApi.getActiveTraitIds(player));
        if (active.removeAll(FACTION_TRAITS)) {
            List<Identifier> revealed = new ArrayList<>(SparkTraitsApi.getRevealedTraitIds(player));
            revealed.removeAll(FACTION_TRAITS);
            SparkTraitsApi.restoreActiveTraitsForRuntime(player, active, revealed);
        }
        SparkTraitsApi.forgetFormerLifeTraits(player);
    }

    /**
     * The Lone Walker's kit: the inventory cleared, then the Outlaw Knife, the Outlaw Gun and the Destruction Crowbar
     * (owner 2026-12-12: "孤行者撬棍改为10s cd"; the 10 s crowbar is its own item, items are never bound to a role);
     * Speed II, Water Breathing and Dolphin's Grace; and {@link LoneWalkerRules#shieldLayers} round-long whiskey layers
     * for the other players alive now (NoellesRoles' whiskey shield, a registered protection in both damage modes, as
     * the Last Stand's Loose End gets).
     * 孤行者的装备：清空背包，然后发放亡命徒之刀、亡命徒之枪与破坏撬棍（所有者 2026-12-12：“孤行者撬棍改为10s cd”；10 秒冷却的
     * 撬棍是一件独立物品，物品永远不绑定职业）；速度 II、水下呼吸与海豚的恩惠；以及按此刻存活的其他
     * 玩家数给出 {@link LoneWalkerRules#shieldLayers} 层整局有效的威士忌护盾（NoellesRoles 的威士忌护盾，两种伤害模式下都是已登记的
     * 保护，与背水一战的亡命徒相同）。
     */
    private static void equip(ServerPlayerEntity player) {
        player.getInventory().clear();
        give(player, SparkDlcItems.outlawKnife());
        give(player, SparkDlcItems.outlawGun());
        give(player, SparkDlcItems.destructionCrowbar());
        applyBuffs(player);
        NoellesShieldLayersCompat.addRoundLongWhiskeyLayers(player,
                LoneWalkerRules.shieldLayers(livingOthers(player)));
    }

    /**
     * Players other than {@code loneWalker} alive in the round and in survival or adventure.
     * 除 {@code loneWalker} 之外、在本局中存活且处于生存或冒险模式的玩家数。
     */
    static int livingOthers(ServerPlayerEntity loneWalker) {
        int count = 0;
        for (ServerPlayerEntity other : loneWalker.getServerWorld().getPlayers()) {
            if (other != loneWalker && GameFunctions.isPlayerPlayingAndAlive(other)
                    && GameFunctions.isPlayerAliveAndSurvival(other)) {
                count++;
            }
        }
        return count;
    }

    private static void give(ServerPlayerEntity player, Item item) {
        ItemStack stack = new ItemStack(item);
        if (!player.giveItemStack(stack)) {
            player.dropItem(stack, false);
        }
    }

    private static void refreshBuffs(ServerWorld world) {
        if (world.getTime() % LoneWalkerRules.BUFF_REFRESH_TICKS != 0) {
            return;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);
        if (!gameComponent.isRunning()) {
            return;
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (LoneWalkerRules.isLoneWalker(gameComponent.getRole(player))
                    && GameFunctions.isPlayerPlayingAndAlive(player)) {
                applyBuffs(player);
            }
        }
    }

    /** Speed II, Water Breathing and Dolphin's Grace, without particles. / 速度 II、水下呼吸与海豚的恩惠，不显示粒子。 */
    private static void applyBuffs(ServerPlayerEntity player) {
        refresh(player, StatusEffects.SPEED, LoneWalkerRules.SPEED_AMPLIFIER);
        refresh(player, StatusEffects.WATER_BREATHING, 0);
        refresh(player, StatusEffects.DOLPHINS_GRACE, 0);
    }

    private static void refresh(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect, int amplifier) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        if (current == null || current.getAmplifier() < amplifier
                || (!current.isInfinite() && current.getDuration() < LoneWalkerRules.BUFF_RENEW_BELOW_TICKS)) {
            player.addStatusEffect(new StatusEffectInstance(effect, LoneWalkerRules.BUFF_TICKS, amplifier,
                    false, false, true));
        }
    }

    /**
     * The Lone Walker's instinct: while the instinct key is held, every other player who is not spectating shows in
     * the Lone Walker's colour (owner: "小丑透视改为孤行者身份颜色的本能透视"). The keyed result needs no killer
     * rights: Wathe shows a keyed event highlight to anyone who holds the key.
     * 孤行者的本能：按住本能键时，其他每名非旁观玩家都以孤行者的身份颜色显示（所有者：“小丑透视改为孤行者身份颜色的本能透视”）。
     * 需按键的结果不要求杀手权限：Wathe 对任何按住本能键的人显示需按键的事件高亮。
     */
    private static FactionInstinctPolicy.@Nullable InstinctResult instinct(PlayerEntity viewer, Entity target,
                                                                         GameWorldComponent gameComponent) {
        if (viewer == target || !(target instanceof PlayerEntity player)
                || GameFunctions.isPlayerSpectatingOrCreative(player)
                || !LoneWalkerRules.isLoneWalker(gameComponent.getRole(viewer))) {
            return null;
        }
        return FactionInstinctPolicy.InstinctResult.show(LoneWalkerRules.COLOR, true, INSTINCT_PRIORITY);
    }

    /**
     * The Lone Walker is immune to blackouts (owner 2026-12-11), every blackout and not only its own entrance one:
     * Wathe blinds everyone outside its killer branch unless a {@code BlackoutEffect.BEFORE} listener answers; this
     * one takes the Blindness away and gives Night Vision for the blackout, as Wathe gives its killers (Wathe removes
     * it again when the lights come back). The instinct key staying usable in the dark is the client's
     * ({@code client.sabotage.BlackoutSightClient}, which reads {@link LoneWalkerRules#isLoneWalker}). Other roles get
     * no answer here.
     * 孤行者免疫停电（所有者 2026-12-11），对所有停电生效，不只是它自己登场时的那一次：Wathe 会让杀手分支之外的所有人失明，除非有
     * {@code BlackoutEffect.BEFORE} 监听器应答；这里去掉失明，并在停电期间给予夜视，与 Wathe 给杀手的一样（来电时 Wathe 会再移除）。
     * 黑暗中本能键仍可用属于客户端（{@code client.sabotage.BlackoutSightClient}，读取 {@link LoneWalkerRules#isLoneWalker}）。
     * 其他身份在这里得不到应答。
     */
    static BlackoutEffect.@Nullable BlackoutResult beforeBlackoutEffect(ServerPlayerEntity player, int durationTicks) {
        if (!LoneWalkerRules.isLoneWalker(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return null;
        }
        player.removeStatusEffect(StatusEffects.BLINDNESS);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, durationTicks, 0,
                false, false, true));
        return BlackoutEffect.BlackoutResult.cancel();
    }

    /**
     * After a kill whose attacker is a Lone Walker (the death's attacker, {@code DeathCause}: a bleed-out is the kill
     * of whoever wounded), StarRailExpress's {@code LooseEndRole.onKill} effect: a crimson spore ring around the Lone
     * Walker, a crit / soul-fire / smoke burst on the victim, and the stab-and-scream cue.
     * 攻击者为孤行者的击杀之后（死亡的攻击者，{@code DeathCause}：流血致死算作造成伤口者的击杀），播放 StarRailExpress
     * {@code LooseEndRole.onKill} 的特效：孤行者周围一圈猩红孢子，受害者处暴击火花 / 灵魂火 / 浓烟，以及刀刺加尖叫的音效。
     */
    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        ServerPlayerEntity attacker = DeathCause.of(victim, reason).attacker();
        if (attacker == null) {
            attacker = killer;
        }
        if (attacker == null || attacker == victim
                || !LoneWalkerRules.isLoneWalker(GameWorldComponent.KEY.get(victim.getWorld()).getRole(attacker))) {
            return;
        }
        ServerWorld world = victim.getServerWorld();
        Vec3d center = attacker.getPos();
        for (int i = 0; i < 20; i++) {
            double angle = (Math.PI * 2 / 20) * i;
            world.spawnParticles(ParticleTypes.CRIMSON_SPORE,
                    center.x + Math.cos(angle) * 1.5, center.y + 1.5, center.z + Math.sin(angle) * 1.5,
                    1, 0.1, 0.1, 0.1, 0.0);
        }
        Vec3d pos = victim.getPos();
        world.spawnParticles(ParticleTypes.CRIT, pos.x, pos.y + 1.0, pos.z, 15, 0.5, 0.5, 0.5, 0.3);
        world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y + 0.5, pos.z, 15, 0.4, 0.6, 0.4, 0.05);
        world.spawnParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 0.8, pos.z, 10, 0.4, 0.4, 0.4, 0.02);
        world.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 1.5F, 0.8F);
        world.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.BLOCK_CHAIN_HIT, SoundCategory.PLAYERS, 1.0F, 1.2F);
        world.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.ENTITY_GHAST_SCREAM, SoundCategory.PLAYERS, 0.6F, 0.7F);
    }

    /**
     * The Lone Walker's win (StarRailExpress): a living Lone Walker who is the only settlement-counted living player
     * wins alone; while one is alive with anybody else counted, every other win is blocked (the round clock running
     * out still ends the round: {@code TIME} is let through). A dead Lone Walker blocks nothing. Counted: playing and
     * alive, not spectating, not excluded from settlement ({@code SettlementExclusions}), not a dormant Fiend, as the
     * Murderous Witch's last-one-standing win counts.
     * 孤行者的胜利（StarRailExpress）：存活的孤行者若是唯一计入结算的存活玩家，即独自获胜；只要有孤行者存活且还有其他计入的人，
     * 其他一切胜利都被阻断（回合计时耗尽仍会结束本局：放行 {@code TIME}）。死去的孤行者什么都不阻断。计入的条件：在局中存活、
     * 不是旁观者、未被结算排除（{@code SettlementExclusions}）、不是休眠魔人，与杀意魔女“最后一人”胜利的计数一致。
     */
    static CheckWinCondition.@Nullable WinResult checkWin(ServerWorld world, GameWorldComponent game,
                                                          GameFunctions.WinStatus status) {
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || status == GameFunctions.WinStatus.TIME) {
            return null;
        }
        ServerPlayerEntity loneWalker = null;
        int othersAlive = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()) {
                continue;
            }
            if (LoneWalkerRules.isLoneWalker(game.getRole(player))) {
                loneWalker = player;
            } else if (!SettlementExclusions.isExcluded(game, player.getUuid())
                    && !FiendParticipation.isDormantFiend(player)) {
                othersAlive++;
            }
        }
        if (loneWalker == null) {
            return null;
        }
        return othersAlive == 0 ? CheckWinCondition.WinResult.neutralWin(loneWalker) : CheckWinCondition.WinResult.block();
    }
}
