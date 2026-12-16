/*
 * Derived from StarRailExpress TouhouHandlers (OnPlayerDeathWithKiller.FINAL_EVENT: Remilia's kill makes a blood
 * servant) at commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapSecurityMonitorViewing;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.BodyRevival;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantComponent;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantLifeService;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithConversion;
import dev.caecorthus.sparkdlc.round.revive.RevivalOffers;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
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
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.SetCameraEntityS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.scavenger.HiddenBodiesWorldComponent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 *   <li>The hold (owner 2026-12-12: "视角应该先固定在原地30s，不能用本能看身份也不能移动（类似假死）"): from the mark until
 *   the answer the dead player is held like a feigning Fiend ({@code FiendFeignService}): spectator camera on their
 *   own corpse while it lies where it fell, otherwise their own view pinned at that spot; no spectator menu teleport
 *   and no possession of another entity's view ({@code ServerPlayerEntityRemiliaHoldMixin},
 *   {@code ServerPlayNetworkHandlerRemiliaHoldMixin}), and no instinct (the owner-synced {@code held} flag,
 *   {@code RemiliaHoldInstinctMixin} on the client). A refusal, a timeout or a rise that cannot happen lets go: they
 *   are an ordinary spectator from then on. The hold also ends when they are no longer a dead spectator of an ACTIVE
 *   round, and yields to a Lone Walker Moment, which holds its watchers' view itself. The mark ends a security-monitor
 *   view, and a client that only begins tracking the corpse later (a reconnect) is told the camera again.</li>
 *   <li>Cut off (owner 2026-12-16: "被蕾米莉亚击杀转化为仆从的玩家将无法看到聊天框且无法听到死亡频道的语音，只有拒绝复活后才能
 *   看到聊天框和才能听死亡频道"): while the {@code held} flag is set ({@link #isCutOff}) the player is sent no player
 *   chat ({@code ServerPlayerEntityRemiliaHoldMixin}), their client draws and opens no chat
 *   ({@code RemiliaHeldChatMixin}), and they hear no dead player ({@code SparkDlcVoiceChatPlugin},
 *   {@link RemiliaRules#heldCannotHear}). Whatever lets go of the hold gives all three back.</li>
 *   <li>No Wraith (owner 2026-12-16: "被蕾米莉亚击杀的玩家将无法变成冤魂"): the mark drops the victim's pending Wraith
 *   conversion, and nothing rolls it again after a refusal. A Wraith is no dead spectator, so the hold would let go
 *   of one, and a Wraith who then fell off the train would be a free spectator who reads every role and can still
 *   rise.</li>
 *   <li>Conscience (owner 2026-12-15): a Remilia holding it at the kill marks nobody of the killer faction
 *   ({@link RemiliaRules#sparesKiller}, nothing is spent), and the servant she makes rises holding it.</li>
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
 * 则到此为止；冷却照样已花费，与 StarRailExpress 在击杀时花费相同。固定（所有者 2026-12-12：“视角应该先固定在原地30s，不能用
 * 本能看身份也不能移动（类似假死）”）：从标记起到答复为止，死者像假死的魔人（{@code FiendFeignService}）一样被固定：尸体仍躺在倒下
 * 之处时旁观视角锁在自己的尸体上，否则以自身视角固定在该处；不能用旁观菜单传送，也不能附身其他实体的视角
 * （{@code ServerPlayerEntityRemiliaHoldMixin}、{@code ServerPlayNetworkHandlerRemiliaHoldMixin}），也没有本能（只同步给本人的
 * {@code held} 标记，客户端的 {@code RemiliaHoldInstinctMixin}）。拒绝、超时或无法站起时解除固定：此后他就是普通的旁观者。不再是
 * ACTIVE 回合的死亡旁观者时固定同样结束；孤行者时刻会自行固定其观看者的视角，此时让位于它。标记会结束监控画面；之后才开始追踪
 * 尸体的客户端（重连）会再被告知一次视角。隔绝（所有者 2026-12-16：“被蕾米莉亚击杀转化为仆从的玩家将无法看到聊天框且无法听到死亡
 * 频道的语音，只有拒绝复活后才能看到聊天框和才能听死亡频道”）：{@code held} 标记为 true 期间（{@link #isCutOff}）不向该玩家发送玩家
 * 聊天（{@code ServerPlayerEntityRemiliaHoldMixin}），其客户端不绘制也打不开聊天（{@code RemiliaHeldChatMixin}），也听不到任何死者
 * 说话（{@code SparkDlcVoiceChatPlugin}、{@link RemiliaRules#heldCannotHear}）。固定一旦解除，三者同时恢复。不变冤魂（所有者
 * 2026-12-16：“被蕾米莉亚击杀的玩家将无法变成冤魂”）：标记会撤销受害者待处理的冤魂转化，拒绝之后也不再补掷。冤魂不是死亡旁观者，
 * 固定会因此解除；此后跳车的冤魂就成了能看所有身份、却仍能站起的自由旁观者。善良（所有者 2026-12-15）：击杀时持有善良的蕾米莉亚不会标记杀手阵营的玩家
 * （{@link RemiliaRules#sparesKiller}，不花费任何东西），她造出的仆从站起时也持有善良。谁转换了谁只为两条提示与回放而记住（{@code MASTERS}，仅在内存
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
    /**
     * Held players whose client has just begun tracking the corpse their server camera already is; server thread only.
     * Vanilla's client ignores a camera packet for an entity it does not know yet (a reconnect sends it before the
     * corpse spawns there), and the server sends none while its camera does not change, so the next hold tick says it
     * again ({@link #onStartTracking}).
     * 客户端刚开始追踪服务端视角所在尸体的被固定玩家；仅服务端线程。原版客户端会忽略指向它尚不认识的实体的视角包（重连时该包先于
     * 尸体在客户端生成而到达），而服务端视角不变时不会再发，因此下一个固定刻重新告知一次（{@link #onStartTracking}）。
     */
    private static final Set<UUID> CAMERA_RESEND = new HashSet<>();
    /**
     * The corpse stops being the camera once it lies farther than this from where it fell (dragged, pushed). The Fiend
     * feign's number. / 尸体离倒下之处超过此距离（被拖走、被推开）后不再作为视角。与魔人假死相同的数值。
     */
    private static final double CORPSE_DRIFT = 0.5;
    /** A held player watching from themselves is pulled back past this. / 以自身视角观看的被固定者偏移超过此距离即被拉回。 */
    private static final double PINNED_DRIFT = 0.05;
    /** How often a held player with no known corpse looks for it again. / 未找到尸体的被固定者每隔多久重新寻找。 */
    private static final int BODY_SEARCH_INTERVAL_TICKS = 20;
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
        EntityTrackingEvents.START_TRACKING.register(RemiliaConversionService::onStartTracking);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> clearMemory());
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> clearMemory());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clearMemory());
        RemiliaReplay.registerPair(RemiliaRules.CONVERTED_EVENT, REPLAY_KEY);
    }

    private static void clearMemory() {
        MASTERS.clear();
        CAMERA_RESEND.clear();
    }

    /**
     * Fabric's {@code START_TRACKING}, which runs before the spawn packet leaves: a held player whose server camera is
     * the corpse now coming into their client's view (a reconnect, the corpse back in range) is told the camera again
     * on the next hold tick, after the spawn. / Fabric 的 {@code START_TRACKING}，在生成包发出之前运行：服务端视角正是
     * 这具刚进入其客户端视野的尸体（重连、尸体重新进入范围）的被固定玩家，会在下一个固定刻、生成之后再被告知一次视角。
     */
    private static void onStartTracking(Entity tracked, ServerPlayerEntity player) {
        if (tracked instanceof PlayerBodyEntity && player.getCameraEntity() == tracked && isHeld(player)) {
            CAMERA_RESEND.add(player.getUuid());
        }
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
        boolean conscience = heldConscience(attacker, game);
        if (RemiliaRules.sparesKiller(conscience,
                FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(victim, game)))) {
            return;
        }
        state.setConvertReadyTick(RemiliaRules.readyTickAfterConversion(now, state.convertReadyTick()));
        // Owner 2026-12-16: "被蕾米莉亚击杀的玩家将无法变成冤魂". The Wraith listener (default phase) has queued this death
        // and activates it at the end of this server tick: dropped here, as the Lone Walker's Refugee drops it. A kill
        // inside her cooldown never gets here and keeps its chance.
        // 所有者 2026-12-16：“被蕾米莉亚击杀的玩家将无法变成冤魂”。冤魂的监听（默认阶段）已把这次死亡排入队列，并将在本服务端刻
        // 结束时激活：在此撤销，做法与孤行者的难民相同。她冷却期间的击杀到不了这里，仍保有转化机会。
        WraithConversion.clearPlayer(victim);
        RemiliaServantComponent mark = RemiliaServantComponent.KEY.get(victim);
        mark.setRiseTick(RemiliaRules.riseTick(now));
        mark.setConscience(conscience);
        // Held from now until the answer; the next tick finds the corpse (or, with none, pins them where they are).
        // A security-monitor view ends first: its delayed camera packet would otherwise show the remote camera while
        // the server holds them at the corpse.
        // 从此刻起固定到答复为止；下一刻找到尸体（没有尸体时把他固定在所在之处）。先结束监控画面：否则其延迟发出的视角包会让
        // 他看到远处的摄像头，而服务端却把他固定在尸体处。
        MapSecurityMonitorViewing.release(victim, true);
        mark.setAnchor(null);
        mark.setHeldBody(null);
        mark.setHeld(true);
        MASTERS.put(victim.getUuid(), attacker.getUuid());
        victim.sendMessage(Text.translatable(MARKED_KEY, TickTime.ceilSeconds(RemiliaRules.SERVANT_RISE_DELAY_TICKS))
                .formatted(Formatting.GOLD), false);
    }

    /**
     * Whether Remilia holds Conscience at this kill. A dead one has lost her traits (Conscience kills her for killing a
     * civilian, before this phase runs), so her death snapshot answers; a living one is judged by what she holds now.
     * 蕾米莉亚在这次击杀时是否持有善良。已死亡的她已失去词条（杀死好人时善良会让她先死，早于本阶段），由死亡快照回答；存活的她按当前
     * 持有的词条判断。
     */
    private static boolean heldConscience(ServerPlayerEntity remilia, GameWorldComponent game) {
        return game.isPlayerDead(remilia.getUuid())
                ? SparkTraitsApi.heldTraitAtDeath(remilia, TraitIds.CONSCIENCE)
                : SparkTraitsApi.hasActiveTrait(remilia, TraitIds.CONSCIENCE);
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
            if (pending.held()) {
                if (!stillHeld(world, player, pending)) {
                    release(player);
                } else if (!RefugeeComponent.isWatcher(player)) {
                    hold(world, player, pending, now);
                }
            }
        }
    }

    /**
     * Whether the hold still applies: a dead spectator of the ACTIVE round who waits to rise or has a question open.
     * 固定是否仍然适用：ACTIVE 回合中仍在等待站起或有未答邀请的死亡旁观者。
     */
    private static boolean stillHeld(ServerWorld world, ServerPlayerEntity player, RemiliaServantComponent state) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        return state.held()
                && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && game.isPlayerDead(player.getUuid())
                && player.isSpectator()
                && (state.awaitingRise() || RevivalOffers.hasOpenOffer(player));
    }

    /**
     * Server truth: the player is held by Remilia's mark now ({@code ServerPlayNetworkHandlerRemiliaHoldMixin}).
     * 服务端判断：该玩家此刻正被蕾米莉亚的标记固定（{@code ServerPlayNetworkHandlerRemiliaHoldMixin}）。
     */
    public static boolean isHeld(@Nullable ServerPlayerEntity player) {
        RemiliaServantComponent state = player == null ? null : RemiliaServantComponent.KEY.getNullable(player);
        // The flag first: nearly every camera change is of a player who is not held. / 先看标记：几乎所有视角切换都与固定无关。
        return state != null && state.held() && player.getWorld() instanceof ServerWorld world
                && stillHeld(world, player, state)
                && !RefugeeComponent.isWatcher(player);
    }

    /**
     * Whether the mark cuts this player off from chat and from the dead's voice (owner 2026-12-16, see the class
     * comment). The component flag alone, the one the owner's client reads: the tick clears it within a tick of the
     * hold ending, and the voice handlers ask off the server thread, where {@link #isHeld} (it reads the open
     * revival offers) must not be called.
     * 该标记是否使这名玩家看不到聊天、听不到死者说话（所有者 2026-12-16，见类注释）。只读组件标记，即本人客户端读取的那一个：
     * 固定结束后一刻之内世界刻就会清除它；语音处理器在服务端线程之外询问，那里不能调用会读取未答复活邀请的 {@link #isHeld}。
     */
    public static boolean isCutOff(@Nullable ServerPlayerEntity player) {
        RemiliaServantComponent state = player == null ? null : RemiliaServantComponent.KEY.getNullable(player);
        return state != null && state.held();
    }

    /**
     * The camera a held player's {@code setCameraEntity} really gets ({@code ServerPlayerEntityRemiliaHoldMixin}): their
     * corpse while it lies where it fell, otherwise themselves, whatever asked for another view (the sneak key, the
     * spectator menu, a click on another entity, a teleport). Everyone else, a released player and a player being
     * revived (off Wathe's dead list first, the house way) get {@code requested}. Reads the remembered corpse only.
     * 被固定玩家的 {@code setCameraEntity} 实际得到的视角（{@code ServerPlayerEntityRemiliaHoldMixin}）：尸体仍躺在倒下之处时为尸体，
     * 否则为其自身，无论是什么要求换视角（潜行键、旁观菜单、点击别的实体、传送）。其他所有人、已解除固定的玩家以及正在被复活的玩家
     * （按统一方式先移出 Wathe 死亡名单）得到 {@code requested}。只读取已记住的尸体。
     */
    public static @Nullable Entity heldCamera(ServerPlayerEntity player, @Nullable Entity requested) {
        if (!isHeld(player)) {
            return requested;
        }
        PlayerBodyEntity body = rememberedBody(player.getServerWorld(), RemiliaServantComponent.KEY.get(player));
        return body != null ? body : player;
    }

    /**
     * One tick of the hold: spectator camera on the corpse while it lies where it fell, otherwise the player's own view
     * pinned at that spot (a spectator flies through walls, so even a small drift is pulled back at once).
     * 固定的一刻：尸体仍躺在倒下之处时旁观视角锁在尸体上，否则以自身视角固定在该处（旁观者可以穿墙，即使轻微偏移也立即拉回）。
     */
    private static void hold(ServerWorld world, ServerPlayerEntity player, RemiliaServantComponent state, long now) {
        if (state.heldBody() == null && (state.anchor() == null || now % BODY_SEARCH_INTERVAL_TICKS == 0L)) {
            PlayerBodyEntity found = BodyRevival.newestBodyOf(world, player.getUuid());
            if (found != null) {
                // Where the corpse lies is where they fell. / 尸体所在之处就是他倒下之处。
                state.setHeldBody(found.getUuid());
                state.setAnchor(found.getPos());
            }
        }
        if (state.anchor() == null) {
            state.setAnchor(player.getPos());
        }
        PlayerBodyEntity body = rememberedBody(world, state);
        Entity camera = body != null ? body : player;
        boolean resend = CAMERA_RESEND.remove(player.getUuid());
        if (player.getCameraEntity() != camera) {
            player.setCameraEntity(camera);
        } else if (resend && camera != player) {
            // Their client has only now spawned the corpse (see CAMERA_RESEND). / 其客户端此刻才生成尸体（见 CAMERA_RESEND）。
            player.networkHandler.sendPacket(new SetCameraEntityS2CPacket(camera));
        }
        player.setVelocity(Vec3d.ZERO);
        Vec3d anchor = state.anchor();
        if (camera == player && anchor != null && drifted(player.getPos(), anchor, PINNED_DRIFT)) {
            player.teleport(world, anchor.x, anchor.y, anchor.z, Set.of(), player.getYaw(), player.getPitch());
        }
    }

    /**
     * The remembered corpse when it is still there and lies where it fell, else null.
     * 已记住的尸体仍在且躺在倒下之处时返回它，否则为 null。
     */
    private static @Nullable PlayerBodyEntity rememberedBody(ServerWorld world, RemiliaServantComponent state) {
        UUID id = state.heldBody();
        Vec3d anchor = state.anchor();
        if (id == null || anchor == null) {
            return null;
        }
        return world.getEntity(id) instanceof PlayerBodyEntity body && body.isAlive() && !body.isRemoved()
                && !drifted(body.getPos(), anchor, CORPSE_DRIFT) ? body : null;
    }

    private static boolean drifted(Vec3d position, Vec3d anchor, double limit) {
        double dx = position.x - anchor.x;
        double dz = position.z - anchor.z;
        return dx * dx + dz * dz > limit * limit || Math.abs(position.y - anchor.y) > limit;
    }

    /**
     * Lets go: the player is an ordinary spectator from now on, their own view back (unless a Lone Walker Moment holds
     * it). / 解除固定：此后该玩家是普通的旁观者，拿回自己的视角（孤行者时刻正固定其视角时除外）。
     */
    static void release(ServerPlayerEntity player) {
        RemiliaServantComponent state = RemiliaServantComponent.KEY.get(player);
        if (!state.held()) {
            return;
        }
        state.setHeld(false);
        CAMERA_RESEND.remove(player.getUuid());
        if (player.getCameraEntity() != player && player.interactionManager.getGameMode() == GameMode.SPECTATOR
                && !RefugeeComponent.isWatcher(player)) {
            player.setCameraEntity(player);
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
            release(dead);
            return false;
        }
        UUID token = RevivalOffers.offer(dead, consent -> answered(dead, consent));
        if (token == null) {
            MASTERS.remove(dead.getUuid());
            release(dead);
        }
        return token != null;
    }

    /**
     * The dead player's answer (a timeout, a disconnect and a round's end answer "no"). True when they stood up. Every
     * answer but a "yes" put off by a Decree domain lets go of them first (a "no" makes them an ordinary spectator).
     * 死者的答复（超时、断线与回合结束都算“否”）。已站起时为 true。除被律令领域推迟的“是”以外，每个答复都先解除固定（“否”使其成为
     * 普通旁观者）。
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
        release(dead);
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
        // The servant cannot roll Conscience, so it is handed over, after RoleAssigned so the trait's own hook takes
        // away the killer walkie-talkie and before the tablet so its first view is a good player's.
        // 仆从无法抽到善良，因此在这里传给它：放在 RoleAssigned 之后，使词条自己的钩子收走杀手对讲机；放在平板之前，使平板的首个视图就是
        // 好人的视图。
        if (RemiliaServantComponent.KEY.get(dead).conscience()) {
            SparkTraitsApi.grantActiveTraitForRuntime(dead, TraitIds.CONSCIENCE);
        }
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
