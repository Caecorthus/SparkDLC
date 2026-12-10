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
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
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
 * The Final Carnival (最后的狂欢, owner 2026-12-09): the one death Dio is spared in a round, and the 30 s of temporary
 * life it buys. One behaviour in both damage modes.
 * <ul>
 *   <li><b>The save</b> ({@link #answer}, the immunity {@link #SAVE_PROTECTION}). Unlocked by the 8th feed. An attack
 *   that would kill a living Dio (every classic kill call; on the pool a hit that would leave the pool lethal,
 *   {@code BodyDamageService.wouldBeLethal}, the Charon's pardon's precedent) and that is not forced, not
 *   trait-terminal, not a death of position and not of a swallowed player is blocked and starts the Carnival. It is
 *   asked after the immunities that decide who may hurt whom (up to the Otherworld target void) and before every
 *   shield, at the place of its classic hook ({@code mixin.role.killer.dio.GameFunctionsDioCarnivalSaveMixin}, HEAD
 *   1045): the Carnival is spent before the shields and the hit it answers asks and spends no shield layer in either
 *   mode (StarRailExpress spends it before armour). A hit that would not kill, and a death the Carnival refuses, go on
 *   to the shields exactly as for a Dio without it.</li>
 *   <li><b>The temporary life.</b> 30 s of world time (it stands still in a time stop), +30 % movement speed as an
 *   attribute modifier, and +30 s for every feed STARTED in it. The pool does not take his hits then
 *   ({@link #keepsOffPool}), so every attack is its weapon's own kill call in both modes, and that call is not offered
 *   to shields ({@link #aroundKill}): an attack that lands kills outright, no shield layer saves him and none is spent
 *   ("期间被击中一次直接死亡"). The immunities are still asked and can still refuse (the faction veto, the duel rules,
 *   the Otherworld void: who may hurt whom), and the death-savers that come later in the kill (Tofana's elixir, the
 *   Last Escape trait) still answer.</li>
 *   <li><b>The end.</b> When the time runs out Dio dies of {@code sparkdlc:dio_final_carnival_end}: forced,
 *   trait-terminal, no killer, every state of the role cleared first. One Carnival a round.</li>
 * </ul>
 * How it meets the savers: the Carnival answers first (before the shields; they sit at the death-commit point), so a
 * Dio who also holds Tofana's elixir or the Last Escape trait keeps those for the hit that would end the Carnival.
 * Last Stand is a civilian trait, Schrödinger's Cat and the Sack Ghost are other roles: a player never holds one of
 * those together with Dio's role.
 * 最后的狂欢（所有者 2026-12-09）：迪奥每局被免去的唯一一次死亡，以及它换来的 30 秒临时生命。两种伤害模式下行为相同。
 * <ul>
 *   <li><b>保命</b>（{@link #answer}，免疫 {@link #SAVE_PROTECTION}）。第 8 次吸食解锁。会杀死存活迪奥的攻击（原模式的每次击杀
 *   调用；血量池上则是会让血量池致死的受击，{@code BodyDamageService.wouldBeLethal}，沿用卡戎宽恕的先例），只要不是强制的、不是
 *   词条终结死因、不是位置性死亡、也不是被吞下的玩家的死亡，就被挡下并开启狂欢。它排在决定“谁能伤害谁”的免疫（直到里世界索敌
 *   作废）之后、所有护盾之前，即其原模式钩子所在的位置（{@code mixin.role.killer.dio.GameFunctionsDioCarnivalSaveMixin}，HEAD
 *   1045）：狂欢先于护盾被用掉，它所回应的那一击在两种模式下都不询问、不消耗任何护盾层（StarRailExpress 在护甲之前消耗它）。
 *   不致命的受击，以及狂欢拒绝的死亡，与没有狂欢的迪奥完全一样继续交给护盾。</li>
 *   <li><b>临时生命。</b>30 秒世界时间（时停中静止）、以属性修饰符给予的 +30% 移动速度，其间每<b>开始</b>一次吸食 +30 秒。此时
 *   血量池不接他的受击（{@link #keepsOffPool}），因此两种模式下每次攻击都是武器自己的击杀调用，而该调用不交给护盾
 *   （{@link #aroundKill}）：落下的攻击直接致死，没有护盾层能救他，也不消耗任何一层（“期间被击中一次直接死亡”）。免疫仍被询问、
 *   仍可拒绝（阵营否决、决斗规则、里世界作废：谁能伤害谁），击杀流程中更靠后的保命效果（托法娜的药剂、绝境逃生词条）仍会作答。</li>
 *   <li><b>结束。</b>时间耗尽时迪奥死于 {@code sparkdlc:dio_final_carnival_end}：强制、词条终结、没有凶手，并先清空职业的全部
 *   状态。每局只有一次狂欢。</li>
 * </ul>
 * 它与保命效果的关系：狂欢最先作答（位于护盾之前，其他的位于死亡落定点），因此同时持有托法娜药剂或绝境逃生词条的迪奥会把它们
 * 留给原本会终结狂欢的那一击。背水一战是平民词条，薛定谔之猫与布袋鬼是别的职业：玩家不可能同时拥有它们与迪奥的职业。
 */
public final class DioCarnival {
    /** The pool exclusion of the temporary life. / 临时生命的血量池排除规则。 */
    public static final Identifier POOL_EXCLUSION = SparkDLC.id("dio_final_carnival");
    /** The save as a protection (an immunity that blocks). Not saved, not on the wire. / 作为保护的保命（挡下攻击的免疫）。不保存，不上线路。 */
    public static final Identifier SAVE_PROTECTION = SparkDLC.id("dio_final_carnival_save");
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
     * Server side: {@link #active} on a player whose live role is Dio. What the two seams below read, so a flag left
     * on a player who is no Dio (any more) never matters.
     * 服务端：当前职业为迪奥的玩家的 {@link #active}。下面两个接缝读取的就是它，因此留在（已）不是迪奥的玩家身上的标记永远不起作用。
     */
    private static boolean livesOnCarnival(ServerPlayerEntity player) {
        return active(player) && DioRules.isDio(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /**
     * {@code attack.api.PoolExclusion}: the pool does not take an attack on a Dio in the Carnival, so the weapon's own
     * kill call runs in both modes. False for every player who is not a Dio.
     * {@code attack.api.PoolExclusion}：血量池不接对狂欢中迪奥的攻击，因此两种模式下执行的都是武器自己的击杀调用。不是迪奥的
     * 玩家一律为 false。
     */
    public static boolean keepsOffPool(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                       @Nullable Identifier reason) {
        return livesOnCarnival(victim);
    }

    /**
     * The save as an immunity, the same in both damage modes ({@code SparkDLC#registerProtections}, at the place of its
     * classic hook: HEAD 1045, after the Otherworld target void and before the dormant Fiend, the Charon's pardon and
     * every shield): an attack that would kill a Dio whose Carnival is ready is {@code blocked} and starts the
     * Carnival; anything else passes, and then nothing is changed. Every classic attack is a kill; on the pool a hit
     * counts when it would leave the pool lethal as it is ({@code BodyDamageService.wouldBeLethal}): a wound starts
     * nothing and goes on to the shields. A bleed-out asks no rule when it lands and reaches this rule through its
     * kill call, as in classic mode. Every victim whose Carnival is not ready, or who is not a Dio, passes at once.
     * 作为免疫的保命，两种伤害模式下相同（{@code SparkDLC#registerProtections}，位于其原模式钩子的位置：HEAD 1045，在里世界索敌
     * 作废之后，休眠恶魔、卡戎的宽恕与所有护盾之前）：会杀死狂欢已就绪的迪奥的攻击被 {@code blocked} 并开启狂欢；其余一律放行，
     * 且不改变任何东西。原模式的每次攻击都是一次击杀；血量池上，受击按现状会让血量池致死时才算
     * （{@code BodyDamageService.wouldBeLethal}）：伤势不会开启任何东西，继续交给护盾。流血致死落下时不询问任何规则，与原模式
     * 一样经其击杀调用到达本规则。狂欢未就绪或不是迪奥的受害者立即放行。
     */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        if (victim == null) {
            return ProtectionAnswer.pass();
        }
        DioComponent state = DioComponent.KEY.get(victim);
        if (!state.carnivalReady()) {
            return ProtectionAnswer.pass();
        }
        Identifier reason = attack.deathReason();
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (!DioRules.isDio(game.getRole(victim)) || !DioRules.carnivalAnswers(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(victim),
                state.carnivalUnlocked(), state.carnivalSpent(), state.carnivalActive(), attack.forced(),
                reason != null && SparkTraitsApi.isTerminalDeathReason(reason),
                reason != null && POSITIONAL_REASONS.contains(reason),
                NoellesTaotieSeekerBridge.isSwallowed(victim))) {
            return ProtectionAnswer.pass();
        }
        // On the pool only a hit that would kill is a death to answer (every classic attack is one).
        // 在血量池上，只有会致死的受击才是需要回应的死亡（原模式的每次攻击都是）。
        if (attack instanceof BodyHit hit && !BodyDamageService.wouldBeLethal(hit)) {
            return ProtectionAnswer.pass();
        }
        try {
            begin(victim, state);
        } catch (RuntimeException exception) {
            // As the dormant Fiend's reaction: a failing side effect never weakens the block.
            // 与休眠恶魔的反应相同：副作用失败绝不削弱这次挡下。
            SparkDLC.LOGGER.error("Dio's Final Carnival failed to start cleanly; the attack stays blocked.", exception);
        }
        return ProtectionAnswer.blocked();
    }

    /**
     * Around Wathe's kill, inside the attack core's own wrap
     * ({@code mixin.role.killer.dio.GameFunctionsDioCarnivalStrikeMixin}): a kill call on a Dio in the Carnival that is
     * not forced or trait-terminal runs as the kill of an attack that goes past every shield
     * ({@code AttackScope.runPastShields}, the victim's side of {@code ignoringShields}): no shield, the native layers
     * included, is asked or spent; every immunity and every death-saver answers it as any kill. Any other kill runs
     * untouched.
     * 包在 Wathe 的击杀之外、攻击核心自身的包装之内（{@code mixin.role.killer.dio.GameFunctionsDioCarnivalStrikeMixin}）：对狂欢中
     * 迪奥的击杀调用，只要不是强制的、也不是词条终结死因，就作为越过所有护盾的攻击的击杀来执行
     * （{@code AttackScope.runPastShields}，即 {@code ignoringShields} 在受害者一侧的对应物）：不询问、不消耗任何护盾（包括原生
     * 护盾层）；每项免疫与每项保命效果都像对待任何击杀一样作答。其他击杀原样执行。
     */
    public static void aroundKill(@Nullable ServerPlayerEntity victim, @Nullable Identifier reason, boolean force,
                                  Runnable kill) {
        if (victim == null || force || reason == null || !livesOnCarnival(victim)
                || SparkTraitsApi.isTerminalDeathReason(reason)) {
            kill.run();
            return;
        }
        AttackScope.runPastShields(victim, kill);
    }

    private static void begin(ServerPlayerEntity dio, DioComponent state) {
        ServerWorld world = dio.getServerWorld();
        state.startCarnival(world.getTime() + DioRules.CARNIVAL_TICKS);
        speed(dio, true);
        // What Wathe does right after the death commits, which the takeover skips (the Sack Ghost's precedent): spent
        // poison never kills again and its poisoner is forgotten; a Knight duel ends for a duelist taken over. On the
        // pool the blocked hit never lands; the wounds from before stop bleeding, so Dio does not bleed out a moment
        // into the Carnival.
        // Wathe 在死亡落定之后会做、而接管跳过的事（沿用布袋鬼的先例）：用尽的毒不会再次致死，下毒者一并清除；被接管的决斗者的
        // 骑士决斗就此结束。在血量池上，被挡下的那一击根本不会落下；此前的伤口停止出血，使迪奥不至于刚进入狂欢就流血而死。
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
