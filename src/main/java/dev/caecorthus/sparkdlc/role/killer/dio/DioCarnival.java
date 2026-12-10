/*
 * Derived from StarRailExpress DIORoleData (activateFinalCarnival, extendTempLife, cancelFinalCarnival) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Set;

/**
 * The Final Carnival (最后的狂欢, owner 2026-12-09): Dio's one death-saver of the round, and the 30 s of temporary
 * life it buys. A death-saver in both damage modes: it answers a kill call, never a hit.
 * <ul>
 *   <li><b>The save.</b> Unlocked by the 8th feed. A kill call on a living Dio that is not forced, not trait-terminal,
 *   not a death of position and not of a swallowed player is cancelled at the head of Wathe's kill
 *   ({@code mixin.role.killer.dio.GameFunctionsDioCarnivalSaveMixin}, HEAD, mixin priority 1045): after the wraps and
 *   the HEAD immunities (who may hurt whom), before the first shield hook, so no shield layer is spent on the hit that
 *   starts the Carnival (StarRailExpress spends it before armour). On the pool the same hook answers the kill of the
 *   lethal hit, and the landing rolls that hit back; so that a shield does not stand in front of the Carnival there
 *   either, an attack on a Dio whose Carnival is ready pierces every absorbing layer ({@link #readyPierce}).</li>
 *   <li><b>The temporary life.</b> 30 s of world time (it stands still in a time stop), +30 % movement speed as an
 *   attribute modifier, and +30 s for every feed STARTED in it. Any kill call that is not forced or trait-terminal
 *   then runs with no immunity and no shield answering it ({@link #aroundKill}), and the pool does not take his hits
 *   ({@link #keepsOffPool}): an attack that reaches him kills outright in both modes ("期间被击中一次直接死亡").
 *   The death-savers that come later in the kill (Tofana's elixir, the Last Escape trait) still answer.</li>
 *   <li><b>The end.</b> When the time runs out Dio dies of {@code sparkdlc:dio_final_carnival_end}: forced,
 *   trait-terminal, no killer, every state of the role cleared first. One Carnival a round.</li>
 * </ul>
 * How it meets the other savers: the Carnival is the first to answer (it sits before the shields, they sit at the
 * death-commit point), so a Dio who also holds Tofana's elixir or the Last Escape trait keeps those for the hit that
 * would end the Carnival. Last Stand is a civilian trait, Schrödinger's Cat and the Sack Ghost are other roles: a
 * player never holds one of those together with Dio's role.
 * 最后的狂欢（所有者 2026-12-09）：迪奥每局唯一的一次保命，以及它换来的 30 秒临时生命。两种伤害模式下都是保命效果：它回应的是
 * 击杀调用，而不是受击。
 * <ul>
 *   <li><b>保命。</b>第 8 次吸食解锁。对存活迪奥的击杀调用，只要不是强制的、不是词条终结死因、不是位置性死亡、也不是被吞下的
 *   玩家的死亡，就在 Wathe 击杀的开头被取消（{@code mixin.role.killer.dio.GameFunctionsDioCarnivalSaveMixin}，HEAD，mixin 优先级
 *   1045）：位于各包装与 HEAD 免疫（谁能伤害谁）之后、第一个护盾钩子之前，因此开启狂欢的那一击不消耗任何护盾层（StarRailExpress
 *   在护甲之前消耗它）。在血量池上，同一个钩子回应致命受击的击杀，落点会撤回那次受击；为了让护盾在那里同样不挡在狂欢之前，
 *   对狂欢已就绪的迪奥的攻击会击穿所有吸收层（{@link #readyPierce}）。</li>
 *   <li><b>临时生命。</b>30 秒世界时间（时停中静止）、以属性修饰符给予的 +30% 移动速度，其间每<b>开始</b>一次吸食 +30 秒。此后
 *   任何非强制、非词条终结的击杀调用都在没有任何免疫与护盾作答的情况下执行（{@link #aroundKill}），血量池也不接他的受击
 *   （{@link #keepsOffPool}）：到达他的攻击在两种模式下都直接致死（“期间被击中一次直接死亡”）。击杀流程中更靠后的保命效果
 *   （托法娜的药剂、绝境逃生词条）仍会作答。</li>
 *   <li><b>结束。</b>时间耗尽时迪奥死于 {@code sparkdlc:dio_final_carnival_end}：强制、词条终结、没有凶手，并先清空职业的全部
 *   状态。每局只有一次狂欢。</li>
 * </ul>
 * 它与其他保命效果的关系：狂欢最先作答（它位于护盾之前，其他的位于死亡落定点），因此同时持有托法娜药剂或绝境逃生词条的迪奥会把
 * 它们留给原本会终结狂欢的那一击。背水一战是平民词条，薛定谔之猫与布袋鬼是别的职业：玩家不可能同时拥有它们与迪奥的职业。
 */
public final class DioCarnival {
    /** The pool exclusion of the temporary life. / 临时生命的血量池排除规则。 */
    public static final Identifier POOL_EXCLUSION = SparkDLC.id("dio_final_carnival");
    /** The pierce floor of a ready Carnival. / 狂欢就绪时的穿透下限。 */
    public static final Identifier READY_PIERCE = SparkDLC.id("dio_final_carnival_ready");
    /** Deaths of position: cancelling one changes nothing, the next tick kills again. / 位置性死亡：取消也无济于事，下一刻会再次致死。 */
    private static final Set<Identifier> POSITIONAL_REASONS = Set.of(
            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.ESCAPED,
            GameConstants.DeathReasons.DROWNED);
    private static final DustParticleEffect BLOOD = new DustParticleEffect(new Vector3f(0.55F, 0.0F, 0.0F), 1.4F);

    private static boolean registered;

    private DioCarnival() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // A real death only cleans up (the Carnival, a feed under way) and keeps its own reason. Bookkeeping, never a
        // protection. Every other victim has neither and nothing happens.
        // 真正的死亡只做清理（狂欢、进行中的吸食），并保留其自身的死因。属于记账，绝不是保护。其他受害者两者都没有，什么也不发生。
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            end(victim);
            if (victim != null) {
                DioComponent state = DioComponent.KEY.get(victim);
                if (state.isFeeding()) {
                    DioFeedService.cancel(victim, state);
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(DioCarnival::tick);
        // The end of the Carnival is no ordinary kill: no trait protection or death-saver answers it.
        // 狂欢的结束不是普通击杀：任何词条保护与保命效果都不对它作答。
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(SparkDlcDeathReasons.DIO_FINAL_CARNIVAL_END));
    }

    /** Whether {@code player} lives on temporary life right now. Safe on both sides (the owner's client). / {@code player} 此刻是否靠临时生命活着。两端可用（本人客户端）。 */
    public static boolean active(@Nullable PlayerEntity player) {
        return player != null && DioComponent.KEY.get(player).carnivalActive();
    }

    /**
     * {@code attack.api.PoolExclusion}: the pool does not take an attack on a Dio in the Carnival, so the weapon's own
     * kill call runs in both modes. The flag is only ever set on a Dio.
     * {@code attack.api.PoolExclusion}：血量池不接对狂欢中迪奥的攻击，因此两种模式下执行的都是武器自己的击杀调用。该标记只会
     * 设在迪奥身上。
     */
    public static boolean keepsOffPool(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                       @Nullable Identifier reason) {
        return active(victim);
    }

    /**
     * {@code attack.api.PierceFloor}: an attack on a Dio whose Carnival is unlocked and unused pierces every absorbing
     * shield layer, so on the pool, as in classic mode, no shield stands between a hit and the Carnival. 0 for every
     * other victim.
     * {@code attack.api.PierceFloor}：对狂欢已解锁且尚未使用的迪奥的攻击会击穿所有吸收型护盾层，因此在血量池上与原模式一样，
     * 没有护盾挡在受击与狂欢之间。其他受害者一律为 0。
     */
    public static int readyPierce(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        return victim != null && DioComponent.KEY.get(victim).carnivalReady() ? Integer.MAX_VALUE : 0;
    }

    /**
     * The head of Wathe's kill. Returns true when the death is taken over: the caller cancels the kill (no death
     * mark, corpse, reward, drops or {@code KillPlayer.AFTER}). Every victim whose Carnival is not ready returns
     * false at once.
     * Wathe 击杀的开头。返回 true 表示接管这次死亡：调用方取消击杀（没有死亡标记、尸体、奖励、掉落与 {@code KillPlayer.AFTER}）。
     * 狂欢未就绪的受害者立即返回 false。
     */
    public static boolean onKill(@Nullable ServerPlayerEntity victim, @Nullable Identifier reason, boolean force) {
        if (victim == null) {
            return false;
        }
        DioComponent state = DioComponent.KEY.get(victim);
        if (!state.carnivalReady()) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (!DioRules.isDio(game.getRole(victim)) || !DioRules.carnivalAnswers(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(victim),
                state.carnivalUnlocked(), state.carnivalSpent(), state.carnivalActive(), force,
                reason != null && SparkTraitsApi.isTerminalDeathReason(reason),
                reason != null && POSITIONAL_REASONS.contains(reason),
                NoellesTaotieSeekerBridge.isSwallowed(victim))) {
            return false;
        }
        begin(victim, state);
        return true;
    }

    /**
     * Around Wathe's kill, inside the attack core's own wrap
     * ({@code mixin.role.killer.dio.GameFunctionsDioCarnivalStrikeMixin}): a kill of a Dio in the Carnival that is not
     * forced or trait-terminal runs as the kill of an attack every protection has answered already, so no immunity and
     * no shield (the native layers included) takes it. Any other kill runs untouched.
     * 包在 Wathe 的击杀之外、攻击核心自身的包装之内（{@code mixin.role.killer.dio.GameFunctionsDioCarnivalStrikeMixin}）：对狂欢中
     * 迪奥的击杀，只要不是强制的、也不是词条终结死因，就作为“所有保护都已作答”的攻击的击杀来执行，因此没有任何免疫与护盾（包括
     * 原生护盾层）会接下它。其他击杀原样执行。
     */
    public static void aroundKill(@Nullable ServerPlayerEntity victim, @Nullable Identifier reason, boolean force,
                                  Runnable kill) {
        if (victim == null || force || reason == null || !active(victim)
                || SparkTraitsApi.isTerminalDeathReason(reason)) {
            kill.run();
            return;
        }
        Attack attack = AttackScope.current(victim);
        if (attack == null) {
            kill.run();
            return;
        }
        AttackScope.runAnswered(attack, true, kill);
    }

    private static void begin(ServerPlayerEntity dio, DioComponent state) {
        ServerWorld world = dio.getServerWorld();
        state.startCarnival(world.getTime() + DioRules.CARNIVAL_TICKS);
        speed(dio, true);
        // What Wathe does right after the death commits, which the takeover skips (the Sack Ghost's precedent): spent
        // poison never kills again and its poisoner is forgotten; a Knight duel ends for a duelist taken over. On the
        // pool the landing has already rolled the lethal hit back; the wounds from before stop bleeding, so Dio does
        // not bleed out a moment into the Carnival.
        // Wathe 在死亡落定之后会做、而接管跳过的事（沿用布袋鬼的先例）：用尽的毒不会再次致死，下毒者一并清除；被接管的决斗者的
        // 骑士决斗就此结束。在血量池上，落点已经撤回了那次致命受击；此前的伤口停止出血，使迪奥不至于刚进入狂欢就流血而死。
        PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(dio);
        poison.reset();
        poison.poisoner = null;
        poison.sync();
        KnightDuelService.endForTakenOverDeath(dio);
        BodyConditions.stopAllBleeding(dio);
        world.spawnParticles(BLOOD, dio.getX(), dio.getBodyY(0.5D), dio.getZ(), 24, 0.35D, 0.5D, 0.35D, 0.0D);
        dio.sendMessage(Text.translatable("message.sparkdlc.dio.final_carnival.activate")
                .formatted(Formatting.DARK_RED, Formatting.BOLD), true);
    }

    /** A feed started: 30 s more while the Carnival runs. / 开始了一次吸食：狂欢进行时再加 30 秒。 */
    static void onFeedStarted(ServerPlayerEntity dio, DioComponent state) {
        if (state.carnivalActive()) {
            state.extendCarnival(DioRules.CARNIVAL_FEED_BONUS_TICKS);
            dio.sendMessage(Text.translatable("message.sparkdlc.dio.final_carnival.extended")
                    .formatted(Formatting.DARK_RED), true);
        }
    }

    /**
     * Settles the Carnival at the END of the server tick, never inside a kill: a living Dio of an ACTIVE round whose
     * time is up dies; one who is alive but held in spectator mode (swallowed, in a Rift Gate) waits and dies on the
     * first tick back; anything else only cleans up.
     * 在服务器刻的<b>末尾</b>结算狂欢，绝不在击杀之内：ACTIVE 回合中时间已到的存活迪奥死亡；存活但被置于旁观模式（被吞下、身处
     * 裂隙门）的则等待，回来的第一刻死亡；其他情况只做清理。
     */
    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            settle(player);
        }
    }

    /** One player's share of {@link #tick}; nothing for a player with no running Carnival. / {@link #tick} 中属于一名玩家的部分；没有进行中狂欢的玩家不做任何事。 */
    static void settle(ServerPlayerEntity player) {
        DioComponent state = DioComponent.KEY.get(player);
        if (!state.carnivalActive()) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        boolean livingDio = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && DioRules.isDio(game.getRole(player)) && GameFunctions.isPlayerPlayingAndAlive(player);
        if (!livingDio) {
            end(player);
        } else if (world.getTime() < state.carnivalEndTick()) {
            // The modifier is temporary (not saved): a Dio who logged back in gets it again here.
            // 该修饰符是临时的（不写入存档）：重新登录的迪奥在这里重新获得它。
            speed(player, true);
        } else if (SparkPlayers.isLivingParticipant(player)) {
            expire(player, state);
        }
    }

    private static void expire(ServerPlayerEntity dio, DioComponent state) {
        // Cleared FIRST: his own saver stays out and nothing kills twice. / <b>先</b>清空：他自己的保命效果不会介入，也不会重复击杀。
        state.clearRole();
        speed(dio, false);
        DioFeedService.cancel(dio, state);
        dio.sendMessage(Text.translatable("message.sparkdlc.dio.final_carnival.ended")
                .formatted(Formatting.DARK_RED), true);
        GameFunctions.killPlayer(dio, true, null, SparkDlcDeathReasons.DIO_FINAL_CARNIVAL_END, true);
    }

    /** Drops a running Carnival without a death of its own (a real death, the role lost, the round over). / 不附带自身死亡地解除进行中的狂欢（真正死亡、失去职业、回合结束）。 */
    static void end(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        DioComponent state = DioComponent.KEY.get(player);
        if (state.carnivalActive()) {
            state.endCarnival();
        }
        speed(player, false);
    }

    private static void speed(ServerPlayerEntity player, boolean on) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        if (!on) {
            speed.removeModifier(DioRules.CARNIVAL_SPEED_MODIFIER_ID);
        } else if (!speed.hasModifier(DioRules.CARNIVAL_SPEED_MODIFIER_ID)) {
            speed.addTemporaryModifier(new EntityAttributeModifier(DioRules.CARNIVAL_SPEED_MODIFIER_ID,
                    DioRules.CARNIVAL_SPEED_BONUS, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}
