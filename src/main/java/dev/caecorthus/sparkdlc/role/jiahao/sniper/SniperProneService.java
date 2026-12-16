package dev.caecorthus.sparkdlc.role.jiahao.sniper;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Sniper's prone skill (owner 2026-12-16), server side: the empty {@code sparkdlc:use_sniper_prone} payload and
 * its receiver, what ends prone, and what a kill made prone costs.
 * <ul>
 *   <li>Toggle: a request that passes {@link SniperRules#mayToggleProne} flips {@link SniperComponent}; a refusal is
 *   silent, and so is a stand-up press where not even a crouch fits ({@link SniperRules#staysProne}). Lying down is
 *   the land-swim crawl (陆泳) the Sphinx Hao's roar forces, held by the Sniper's own mixin
 *   ({@code PlayerEntitySniperProneMixin}). No cooldown, no duration, no cost and no replay line: the key is free,
 *   as NoellesRoles' Morphling corpse toggle is. The rifle is not asked: it raises and fires from any pose.</li>
 *   <li>Ends: the key, the Sniper's death, a Wathe reset, any role assignment, a relog (the component is unsaved).
 *   Prone never follows a player into another role, round or life.</li>
 *   <li>Reveal: a passive of the role at {@code KillPlayer.AFTER}, never of the rifle (items are not bound to a
 *   role). When the player who answers for a death ({@link DeathCause#attacker()}: a bleed-out is the kill of whoever
 *   wounded; else Wathe's killer) is a living Sniper who lies prone at that moment, whatever the weapon, the Sniper
 *   glows for {@link SniperRules#PRONE_KILL_GLOW_TICKS} and the Corrupt Cop's "颗秒" clip plays at the Sniper for
 *   everyone in range, the way the Corrupt Cop's execution sound is played.</li>
 * </ul>
 * 狙击手趴下技能（所有者 2026-12-16）的服务端：空的 {@code sparkdlc:use_sniper_prone} 数据包及其接收器、趴下如何结束，以及趴着
 * 击杀的代价。
 * <ul>
 *   <li>切换：通过 {@link SniperRules#mayToggleProne} 的请求翻转 {@link SniperComponent}；被拒绝时没有任何提示，在连潜行都
 *   容不下的地方按键站起同样如此（{@link SniperRules#staysProne}）。趴下就是狮身豪豪气冲天所强制的陆泳，由狙击手自己的 mixin
 *   （{@code PlayerEntitySniperProneMixin}）保持。没有冷却、时长、消耗，也不写
 *   回放：这个键是免费的，与 NoellesRoles 变形者的变尸体切换一样。不询问步枪：它在任何姿势下都能举起与开火。</li>
 *   <li>结束：按键、狙击手死亡、Wathe 重置、任何一次身份分配、重新登录（组件不存盘）。趴下不会跟着玩家进入另一个职业、另一局
 *   或另一条命。</li>
 *   <li>暴露：这是职业在 {@code KillPlayer.AFTER} 上的被动，绝不属于步枪（物品不绑定职业）。当为一次死亡负责的玩家
 *   （{@link DeathCause#attacker()}：流血致死算造成伤口者的击杀；否则取 Wathe 的凶手）是此刻正趴着的存活狙击手时，不论武器，
 *   狙击手发光 {@link SniperRules#PRONE_KILL_GLOW_TICKS}，并在狙击手所在位置向范围内所有人播放黑警的「颗秒」，播放方式与黑警的
 *   处决音效相同。</li>
 * </ul>
 */
public final class SniperProneService {
    private static boolean registered;

    private SniperProneService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(UseSniperProneC2SPacket.ID, UseSniperProneC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseSniperProneC2SPacket.ID,
                (payload, context) -> tryToggle(context.player()));
        RoleAssigned.EVENT.register((player, role) -> SniperComponent.KEY.get(player).setProne(false));
        ResetPlayer.EVENT.register(player -> SniperComponent.KEY.get(player).setProne(false));
        KillPlayer.AFTER.register(SniperProneService::afterKill);
    }

    /**
     * Called on the server thread for every request; every gate is read from server state, so the client only asks.
     * 每个请求都在服务端线程调用；每道门槛都从服务端状态读取，客户端只能“请求”。
     */
    public static void tryToggle(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        if (!SniperRules.mayToggleProne(
                SniperRules.isSniperRole(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player),
                ControlExpertStun.isStunned(player),
                NoellesSilenceBridge.isSilenced(player),
                SparkTraitsApi.isRoleSkillBlocked(player))) {
            return;
        }
        SniperComponent state = SniperComponent.KEY.get(player);
        if (SniperRules.staysProne(state.isProne(), SniperComponent.forcesCrawl(player), hasRoomToCrouch(player))) {
            return;
        }
        state.setProne(!state.isProne());
        // Down at once instead of on the next pose update; standing up is left to vanilla, which crouches where
        // there is no room to stand. / 立即趴下而不是等下一次姿势更新；站起交给原版，没有空间站立时它会改为潜行。
        if (SniperComponent.forcesCrawl(player)) {
            player.setSprinting(false);
            player.setPose(EntityPose.SWIMMING);
        }
    }

    /**
     * Vanilla's own test of whether a player leaves the crawl ({@code PlayerEntity#canChangeIntoPose}, protected):
     * where a crouch does not fit, {@code updatePose} keeps {@link EntityPose#SWIMMING}.
     * 原版判断玩家能否离开匍匐的同一检查（{@code PlayerEntity#canChangeIntoPose}，protected）：容不下潜行的地方，
     * {@code updatePose} 会保持 {@link EntityPose#SWIMMING}。
     */
    private static boolean hasRoomToCrouch(ServerPlayerEntity player) {
        return player.getWorld().isSpaceEmpty(player,
                player.getDimensions(EntityPose.CROUCHING).getBoxAt(player.getPos()).contract(1.0E-7D));
    }

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        SniperComponent.KEY.get(victim).setProne(false);
        ServerPlayerEntity attacker = DeathCause.of(victim, reason).attacker();
        if (attacker == null) {
            attacker = killer;
        }
        if (attacker == null) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getServerWorld());
        // Cheapest exit first: no other role's kill reads the Sniper's component. / 最廉价的出口在前：其他职业的击杀不会读取
        // 狙击手的组件。
        if (!SniperRules.isSniperRole(game.getRole(attacker))) {
            return;
        }
        if (SniperRules.revealsProneKill(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(attacker) && !attacker.isSpectator(),
                SniperComponent.KEY.get(attacker).isProne(),
                attacker == victim,
                SparkTraitsApi.isLastStandDeathIntercepted(victim))) {
            reveal(attacker);
        }
    }

    private static void reveal(ServerPlayerEntity sniper) {
        sniper.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, SniperRules.PRONE_KILL_GLOW_TICKS, 0,
                false, false, true));
        // As NoellesRoles plays the Corrupt Cop's execution sound: at the killer, for everyone in range, MASTER.
        // 与 NoellesRoles 播放黑警处决音效的方式相同：在击杀者位置，范围内所有人都能听到，MASTER 类别。
        sniper.getServerWorld().playSound(null, sniper.getX(), sniper.getY(), sniper.getZ(),
                SparkDlcSounds.SNIPER_PRONE_KILL, SoundCategory.MASTER, 1.0F, 1.0F);
    }
}
