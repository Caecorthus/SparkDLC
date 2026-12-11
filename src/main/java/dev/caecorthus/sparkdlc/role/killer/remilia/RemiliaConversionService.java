/*
 * Derived from StarRailExpress TouhouHandlers (OnPlayerDeathWithKiller.FINAL_EVENT: Remilia's kill makes a blood
 * servant) at commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.role.BodyRevival;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantComponent;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantLifeService;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import dev.caecorthus.sparkdlc.round.revive.RevivalOffers;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.scavenger.HiddenBodiesWorldComponent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Remilia's passive (owner 2026-12-09: "杀死玩家后，玩家将成为你的仆从（冷却120s）", StarRailExpress
 * {@code OnPlayerDeathWithKiller.FINAL_EVENT}).
 * <ul>
 *   <li>The mark: a {@code KillPlayer.AFTER} listener in a phase of its own after the default one (StarRailExpress's
 *   final event: every other death listener has run, so a Refugee is already queued and a death-saver has already
 *   answered). When {@link RemiliaRules#converts} holds for the death's cause, her 120 s cooldown starts at the kill
 *   and the victim's {@code riseTick} is set 30 s ahead; otherwise nothing is spent. Bookkeeping after the kill, never
 *   a protection (listed in {@code damage-parity.gradle}).</li>
 *   <li>The rise: at {@code riseTick} the dead player, if still an online dead spectator of the ACTIVE round with a
 *   body the Cat Necromancer could raise ({@code CatNecromancerRules.revivableBody}: the newest, real, visible one),
 *   is asked through {@link RevivalOffers}, as every revival of the mod asks first. On acceptance everything is
 *   checked again and the dead stands up at the body exactly as the Cat Necromancer's Cat Killer does
 *   ({@link BodyRevival#standUpAs}) as a servant with no coins, one knife and a tablet (every round role carries one;
 *   it is how a killer turns the lights off here, and the rise empties the inventory), and its 180 s begin. A refusal,
 *   a timeout or a body that is gone ends it; the cooldown stays spent, as StarRailExpress spends it at the kill.</li>
 *   <li>Who made whom is remembered only for the two lines and the replay ({@code MASTERS}, in memory): the rise works
 *   without it.</li>
 * </ul>
 * 蕾米莉亚的被动（所有者 2026-12-09：“杀死玩家后，玩家将成为你的仆从（冷却120s）”，StarRailExpress
 * {@code OnPlayerDeathWithKiller.FINAL_EVENT}）。标记：位于默认阶段之后自有阶段中的 {@code KillPlayer.AFTER} 监听（对应
 * StarRailExpress 的最终事件：其他死亡监听都已执行，难民已经排队，免死也已作答）。按死因判定 {@link RemiliaRules#converts} 成立时，
 * 她的 120 秒冷却从击杀时开始，受害者的 {@code riseTick} 设为 30 秒之后；否则不花费任何东西。这是击杀之后的记账，从不是保护（列于
 * {@code damage-parity.gradle}）。站起：到 {@code riseTick} 时，死者若仍是 ACTIVE 回合中在线的死亡旁观者，并且有一具猫娘召唤师能复活
 * 的尸体（{@code CatNecromancerRules.revivableBody}：最新、真实、可见的那具），就经 {@link RevivalOffers} 询问，与本模组的每种复活
 * 一样先问。接受后重新检查一切，死者与猫娘召唤师的猫娘杀手完全一样地在尸体处站起（{@link BodyRevival#standUpAs}），成为仆从：没有
 * 金币、一把刀和一台平板（每个局内身份都带着一台；在这里杀手靠它关灯，而站起会清空背包），180 秒随之开始。拒绝、超时或尸体已不在
 * 则到此为止；冷却照样已花费，与 StarRailExpress 在击杀时花费相同。谁转换了谁只为两条提示与回放而记住（{@code MASTERS}，仅在内存
 * 中）：没有它也能站起。
 */
public final class RemiliaConversionService {
    /**
     * Runs after the default phase of {@code KillPlayer.AFTER}: every other death listener has had its say.
     * 排在 {@code KillPlayer.AFTER} 默认阶段之后：其他死亡监听都已处理完毕。
     */
    static final Identifier CONVERT_PHASE = SparkDLC.id("remilia_convert");
    static final String MARKED_KEY = "message.sparkdlc.remilia_blood_servant.marked";
    static final String RISEN_KEY = "message.sparkdlc.remilia_blood_servant.risen";
    static final String CONVERTED_KEY = "message.sparkdlc.remilia.converted";
    static final String REPLAY_KEY = "replay.global.sparkdlc.remilia_converted";

    /**
     * Victim uuid to the uuid of the Remilia whose kill marked them; server thread only, for the lines and the replay.
     * 受害者 uuid 对应标记他的那名蕾米莉亚的 uuid；仅服务端线程，只用于提示与回放。
     */
    private static final Map<UUID, UUID> MASTERS = new HashMap<>();
    private static boolean registered;

    private RemiliaConversionService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.addPhaseOrdering(Event.DEFAULT_PHASE, CONVERT_PHASE);
        KillPlayer.AFTER.register(CONVERT_PHASE, RemiliaConversionService::afterKill);
        // Every role assignment and every Wathe reset starts from "ready": no opening cooldown (StarRailExpress sets
        // none). / 每次身份分配与每次 Wathe 重置都回到“就绪”：没有开局冷却（StarRailExpress 未设置）。
        RoleAssigned.EVENT.register((player, role) -> RemiliaComponent.KEY.get(player).clear());
        ResetPlayer.EVENT.register(player -> RemiliaComponent.KEY.get(player).clear());
        ServerTickEvents.END_WORLD_TICK.register(RemiliaConversionService::tick);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> MASTERS.clear());
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> MASTERS.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> MASTERS.clear());
        RemiliaReplay.registerPair(RemiliaRules.CONVERTED_EVENT, REPLAY_KEY);
    }

    /**
     * The mark (see the class comment). The death's cause decides who answers for it, so a bleed-out counts for the
     * Remilia who wounded and another role's kill never reaches past the first check.
     * 标记（见类注释）。由死因决定谁为这次死亡负责，因此流血致死算在造成伤口的蕾米莉亚名下，其他职业的击杀过不了第一道检查。
     */
    static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (victim == null || !(victim.getWorld() instanceof ServerWorld world)) {
            return;
        }
        ServerPlayerEntity attacker = DeathCause.of(victim, deathReason).attacker();
        if (attacker == null) {
            attacker = killer;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (attacker == null || !RemiliaRules.isRemilia(game.getRole(attacker))) {
            return;
        }
        long now = world.getTime();
        RemiliaComponent state = RemiliaComponent.KEY.get(attacker);
        Role victimRole = game.getRole(victim);
        if (!RemiliaRules.converts(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                true,
                attacker == victim,
                game.isPlayerDead(victim.getUuid()),
                state.convertCooldownRemaining(now) <= 0,
                RemiliaRules.ownedElsewhere(
                        LoneWalkerRules.isLoneWalker(victimRole),
                        RefugeeComponent.get(world).hasPending(victim.getUuid()),
                        CatKillerRules.isCatKiller(victimRole),
                        RemiliaServantRules.isServant(victimRole),
                        victimRole != null && WatheRoles.LOOSE_END.identifier().equals(victimRole.identifier()),
                        SparkTraitsApi.isLastStandDeathIntercepted(victim)))) {
            return;
        }
        state.setConvertReadyTick(RemiliaRules.readyTickAfterConversion(now, state.convertReadyTick()));
        RemiliaServantComponent.KEY.get(victim).setRiseTick(RemiliaRules.riseTick(now));
        MASTERS.put(victim.getUuid(), attacker.getUuid());
        victim.sendMessage(Text.translatable(MARKED_KEY, TickTime.ceilSeconds(RemiliaRules.SERVANT_RISE_DELAY_TICKS))
                .formatted(Formatting.GOLD), false);
    }

    /**
     * Every world tick: a player whose {@code riseTick} has come stops waiting and is asked; one who could rise but is
     * being asked by another revival waits a little longer instead. The tick is saved with the player, so one who was
     * away at that moment is settled when back in a world.
     * 每个世界刻：{@code riseTick} 已到的玩家不再等待并被询问；能站起却正被另一种复活询问的玩家则再等一会儿。该时刻随玩家保存，因此当时不在的玩家回到某个世界后再结算。
     */
    static void tick(ServerWorld world) {
        long now = world.getTime();
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            RemiliaServantComponent pending = RemiliaServantComponent.KEY.get(player);
            if (pending.awaitingRise() && now >= pending.riseTick()) {
                PlayerBodyEntity corpse = risingBody(player);
                if (corpse != null && DecreeEntryGates.blocksRevival(null, world, corpse.getPos())) {
                    // Decree Mage 禁止复活: the corpse lies in the domain, so the rise is put off, not lost; it is asked
                    // again shortly, for as long as the domain lasts. / 律令法师“禁止复活”：尸体位于领域内，站起被暂缓而不是
                    // 作废；领域持续期间每隔片刻再问一次。
                    pending.setRiseTick(now + RemiliaRules.SERVANT_RISE_RETRY_TICKS);
                    continue;
                }
                if (corpse != null && RevivalOffers.hasOpenOffer(player)) {
                    // Another revival is asking them right now (one offer at a time): wait for its answer. Accepting
                    // it assigns a role, which ends this wait; refusing it leaves this one to come.
                    // 另一种复活此刻正在询问他们（同一时间只有一份邀请）：等它有了答复。接受会分配身份，从而结束这次等待；拒绝则
                    // 轮到这一份。
                    pending.setRiseTick(now + RemiliaRules.SERVANT_RISE_RETRY_TICKS);
                    continue;
                }
                pending.setRiseTick(0L);
                offerRise(player);
            }
        }
    }

    /**
     * Server only: asks a dead player whose time has come. True when the offer went out; false (nothing more happens)
     * when they cannot rise now or cannot be asked.
     * 仅服务端：询问时刻已到的死者。邀请已发出时为 true；此刻不能站起或无法询问时为 false（此后不再发生任何事）。
     */
    static boolean offerRise(ServerPlayerEntity dead) {
        if (risingBody(dead) == null) {
            MASTERS.remove(dead.getUuid());
            return false;
        }
        UUID token = RevivalOffers.offer(dead, consent -> answered(dead, consent));
        if (token == null) {
            MASTERS.remove(dead.getUuid());
        }
        return token != null;
    }

    /**
     * The dead player's answer (a timeout, a disconnect and a round's end answer "no"). True when they stood up.
     * 死者的答复（超时、断线与回合结束都算“否”）。已站起时为 true。
     */
    private static boolean answered(ServerPlayerEntity dead, boolean consent) {
        PlayerBodyEntity corpse = consent ? risingBody(dead) : null;
        if (corpse != null && DecreeEntryGates.blocksRevival(null, dead.getWorld(), corpse.getPos())) {
            // Decree Mage 禁止复活: a domain reached the corpse while they were deciding. The "yes" is not spent: they
            // wait again and are asked anew once the tick finds the corpse free.
            // 律令法师“禁止复活”：死者考虑期间领域覆盖了尸体。这次“同意”不作数：重新等待，待世界刻发现尸体不在领域内时再次询问。
            RemiliaServantComponent.KEY.get(dead).setRiseTick(
                    dead.getWorld().getTime() + RemiliaRules.SERVANT_RISE_RETRY_TICKS);
            return false;
        }
        if (consent && rise(dead)) {
            return true;
        }
        MASTERS.remove(dead.getUuid());
        return false;
    }

    /**
     * The corpse the dead player would stand up at, or null when they cannot rise now: the round is ACTIVE, they are
     * online, and their newest corpse passes the Cat Necromancer's corpse rules (in the round, dead, spectating, a real
     * and visible body, no Last Stand owning the death).
     * 死者将在其处站起的尸体；此刻不能站起时为 null：回合为 ACTIVE、本人在线，且其最新的尸体通过猫娘召唤师的尸体规则（属于本局、
     * 已死亡、处于旁观、真实且可见的尸体、死亡未被背水一战接管）。
     */
    private static @Nullable PlayerBodyEntity risingBody(ServerPlayerEntity dead) {
        ServerWorld world = dead.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        UUID id = dead.getUuid();
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || world.getServer().getPlayerManager().getPlayer(id) != dead) {
            return null;
        }
        PlayerBodyEntity body = BodyRevival.newestBodyOf(world, id);
        if (body == null) {
            return null;
        }
        return CatNecromancerRules.revivableBody(
                true,
                game.hasAnyRole(id),
                game.isPlayerDead(id),
                dead.isSpectator(),
                false,
                true,
                SparkTraitsApi.isFakeDeathBody(body),
                HiddenBodiesWorldComponent.KEY.get(world).isHidden(id),
                SparkTraitsApi.isLastStandDeathIntercepted(dead)) ? body : null;
    }

    /**
     * The accepted branch: checks everything again, then the dead stands up as a servant. False when they can no
     * longer rise.
     * “已接受”分支：重新检查一切，然后死者作为仆从站起。已不能站起时为 false。
     */
    private static boolean rise(ServerPlayerEntity dead) {
        PlayerBodyEntity body = risingBody(dead);
        if (body == null) {
            return false;
        }
        ServerWorld world = dead.getServerWorld();
        UUID id = dead.getUuid();
        Role servant = SparkDlcRoles.remiliaServant();
        BodyRevival.standUpAs(world, dead, body, servant, RemiliaRules.CONVERTED_EVENT,
                RemiliaServantRules.RISE_BALANCE, "Remilia conversion");
        // After RoleAssigned, so no role listener takes them back: the 180 s (the servant's own RoleAssigned listener
        // has normally started them already; this is the same tick), the knife and the tablet.
        // 在 RoleAssigned 之后，使职业监听器不会把它们收回：180 秒（仆从自己的 RoleAssigned 监听通常已经开始计时；这里是同一刻）、
        // 刀与平板。
        RemiliaServantLifeService.begin(dead);
        dead.giveItemStack(new ItemStack(WatheItems.KNIFE));
        if (dead.giveItemStack(new ItemStack(SparkDlcItems.tablet()))) {
            // As the tablet's own mid-round grant does: the new holder's view at once.
            // 与平板自身的局中补发相同：立即下发新持有者的视图。
            TabletStateService.syncTo(dead);
        }

        UUID masterId = MASTERS.remove(id);
        ServerPlayerEntity master = masterId == null ? null : world.getServer().getPlayerManager().getPlayer(masterId);
        Role remilia = SparkDlcRoles.remilia();
        Text masterName = master != null ? master.getName()
                : Text.translatable(RoleDisplayTextRules.roleTranslationKey(remilia)).withColor(remilia.color());
        dead.sendMessage(Text.translatable(RISEN_KEY, masterName).formatted(Formatting.GOLD), false);
        if (master != null) {
            master.sendMessage(Text.translatable(CONVERTED_KEY, dead.getName()).formatted(Formatting.GREEN), true);
        }
        NbtCompound extra = new NbtCompound();
        extra.putUuid("target", id);
        if (master == null && masterId != null) {
            // An offline Remilia is still the one who did it. / 离线的蕾米莉亚仍是做这件事的人。
            extra.putUuid("actor", masterId);
        }
        GameRecordManager.recordGlobalEvent(world, RemiliaRules.CONVERTED_EVENT, master, extra);
        return true;
    }
}
