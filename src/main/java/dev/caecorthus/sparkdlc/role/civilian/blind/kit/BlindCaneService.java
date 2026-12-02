package dev.caecorthus.sparkdlc.role.civilian.blind.kit;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindComponent;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindParticipants;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.caecorthus.sparkdlc.role.civilian.blind.net.BlindPulseS2CPayload;
import dev.caecorthus.sparkdlc.role.civilian.blind.net.BlindPulseSender;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowForm;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.TypedActionResult;

/**
 * Server side of the White Cane: the tap (validated here, no custom packet), its public sound (D6), the CANE pulse to
 * the Blind (15-block environment, players within 5 blocks, invisible ones included, D4), the 10-tick re-scan that adds
 * players entering the radius while the 5 s window lasts, and the raise-only hotbar cooldown. Server thread only.
 * Owner 2026-12-01 ("凡是单独作为物品永远不绑定角色"): the tap reads no role. Any living participant who holds a cane taps
 * it, on the cane cooldown of his own {@code sparkdlc:blind} component, and receives the same CANE pulse; a sighted
 * client outlines the players it lists ({@code BlindCaneOutlineClientHooks}) instead of drawing the Blind's echo view.
 * 盲杖的服务端部分：敲击（在此校验，无自定义数据包）、公开的敲击声（D6）、发给盲人的 CANE 脉冲（15 格环境、5 格内玩家，
 * 含隐身者，D4）、在 5 秒窗口内每 10 刻补充新进入半径的玩家，以及只增不减的快捷栏冷却。仅服务端线程。
 * 所有者 2026-12-01（“凡是单独作为物品永远不绑定角色”）：敲击不读取职业。任何持有盲杖的存活参与者都能敲击，使用其自身
 * {@code sparkdlc:blind} 组件中的盲杖冷却，并收到同样的 CANE 脉冲；视力正常的客户端为其中列出的玩家描边
 * （{@code BlindCaneOutlineClientHooks}），而不是绘制盲人的回声画面。
 */
public final class BlindCaneService {
    private static final float TAP_VOLUME = 1.0F;
    private static final float TAP_PITCH = 1.0F;
    /** Entity ids already revealed in each Blind's current cane window. / 每名盲人当前盲杖窗口内已显示的实体 id。 */
    private static final Map<UUID, IntOpenHashSet> REVEALED = new HashMap<>();

    private BlindCaneService() {
    }

    /**
     * A cane tap from {@code WhiteCaneItem#use} on the server. A refusal (swallowed, psycho mode, stunned, not ready)
     * costs nothing; vanilla has already refused the use while the item cooldown runs.
     * 来自服务端 {@code WhiteCaneItem#use} 的盲杖敲击。拒绝（被吞下、疯魔模式、眩晕、未就绪）时不消耗任何东西；物品冷却
     * 期间原版已拒绝使用。
     */
    public static TypedActionResult<ItemStack> use(ServerPlayerEntity blind, ItemStack stack) {
        ServerWorld world = blind.getServerWorld();
        long now = world.getTime();
        BlindComponent state = BlindComponent.KEY.get(blind);
        boolean roundActive = GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        // No role and no grant is asked: a Blind's kit is always granted before the round is ACTIVE, and another
        // holder taps on his own (initially ready) cane cooldown. The component's match stays unbound for him, so a
        // later assignment as the Blind is still a fresh grant with its round-start cooldowns.
        // 不询问职业与发放状态：盲人的道具在回合进入 ACTIVE 之前必然已发放，其他持有者使用自己（初始即就绪）的盲杖冷却。
        // 对他而言组件不绑定对局，因此之后被分配为盲人时仍是带开局冷却的全新发放。
        if (!BlindKitRules.canUseCane(BlindParticipants.isLivingParticipant(blind), roundActive,
                NoellesTaotieSeekerBridge.isSwallowed(blind),
                BlindParticipants.isInPsychoMode(blind), ControlExpertStun.isStunned(blind), state.caneReady(now))) {
            return TypedActionResult.fail(stack);
        }
        BlindKitRules.Window window = BlindKitRules.caneUse(now);
        state.setCane(window.activeUntilTick(), window.readyTick());
        writeItemCooldown(blind, BlindKitRules.CANE_USE_ITEM_COOLDOWN_TICKS);
        playTap(blind, world);
        int[] players = playersInReach(blind);
        IntOpenHashSet revealed = new IntOpenHashSet(players);
        REVEALED.put(blind.getUuid(), revealed);
        send(blind, BlindRules.CANE_ENVIRONMENT_RADIUS, BlindRules.CANE_ACTIVE_TICKS, players);
        // CONSUME, never SUCCESS: no arm swing reveals the hidden cane. / 返回 CONSUME 而非 SUCCESS：不挥手暴露隐藏的盲杖。
        return TypedActionResult.consume(stack);
    }

    /** Whether this player has a cane window being re-scanned. / 该玩家是否有正在补扫的盲杖窗口。 */
    public static boolean hasWindow(UUID player) {
        return REVEALED.containsKey(player);
    }

    /**
     * Per-tick upkeep for a living holder with a cane window (an active Blind every tick): while the cane window lasts, every {@link BlindKitRules#CANE_RESCAN_TICKS}
     * the players who entered the 5-block radius are sent as a zero-radius CANE pulse lasting the rest of the window
     * (no new environment reveal); the window's memory is dropped when it ends.
     * 激活盲人的每 tick 维护：盲杖窗口内每隔 {@link BlindKitRules#CANE_RESCAN_TICKS} 刻，把新进入 5 格半径的玩家以零半径、
     * 持续到窗口结束的 CANE 脉冲发送（不新增环境照亮）；窗口结束时丢弃其记录。
     */
    public static void tickHolder(ServerPlayerEntity blind) {
        long now = blind.getServerWorld().getTime();
        long activeUntil = BlindComponent.KEY.get(blind).caneActiveUntilTick();
        if (now >= activeUntil) {
            REVEALED.remove(blind.getUuid());
            return;
        }
        // A swallowed Blind receives no pulses (C7); the window's memory waits for the release.
        // 被吞下的盲人收不到脉冲（C7）；窗口记录保留到被放出。
        if (!BlindKitRules.caneRescanDue(now, activeUntil) || NoellesTaotieSeekerBridge.isSwallowed(blind)) {
            return;
        }
        IntOpenHashSet revealed = REVEALED.computeIfAbsent(blind.getUuid(), ignored -> new IntOpenHashSet());
        int[] entrants = BlindKitRules.entrants(playersInReach(blind), revealed::contains,
                BlindPulseS2CPayload.MAX_PLAYER_IDS);
        if (entrants.length == 0) {
            return;
        }
        for (int id : entrants) {
            revealed.add(id);
        }
        send(blind, 0.0F, (int) (activeUntil - now), entrants);
    }

    /** Forgets one Blind's cane window. / 忘记某名盲人的盲杖窗口。 */
    static void forget(UUID player) {
        REVEALED.remove(player);
    }

    static void forgetAll() {
        REVEALED.clear();
    }

    /**
     * Hotbar cooldown of the cane: raise-only (a forced cooldown such as the Fiend aura is never shortened), written
     * exactly through {@code SparkTraitsApi.setExactItemCooldownRemaining} so Fast Hands does not shorten it.
     * 盲杖的快捷栏冷却：只增不减（魔人光环等强制冷却永不被缩短），经 {@code SparkTraitsApi.setExactItemCooldownRemaining}
     * 精确写入使“快手”无法缩短。
     */
    static void writeItemCooldown(ServerPlayerEntity player, int ticks) {
        Item cane = SparkDlcItems.whiteCane();
        BlindKitRules.writeRaisedCooldown(remainingItemCooldown(player, cane), ticks,
                merged -> SparkTraitsApi.setExactItemCooldownRemaining(player, cane, merged));
    }

    /**
     * Public tap for everyone else in vanilla range (the perception pipeline relays it to other Blinds, D6), plus a
     * private copy for the tapping Blind; private sounds never reach the perception hook, so no extra pulse follows.
     * 公开敲击声供原版范围内的其他人听到（感知管线会转给其他盲人，D6），另给敲击的盲人一份私有副本；
     * 私有声音不会进入感知钩子，因此不会多出脉冲。
     */
    private static void playTap(ServerPlayerEntity blind, ServerWorld world) {
        world.playSound(blind, blind.getX(), blind.getY(), blind.getZ(), BlindSounds.caneTap(), SoundCategory.PLAYERS,
                TAP_VOLUME, TAP_PITCH);
        blind.playSoundToPlayer(BlindSounds.caneTap(), SoundCategory.PLAYERS, TAP_VOLUME, TAP_PITCH);
    }

    private static int[] playersInReach(ServerPlayerEntity blind) {
        IntArrayList ids = new IntArrayList();
        for (ServerPlayerEntity other : blind.getServerWorld().getPlayers()) {
            if (ids.size() >= BlindPulseS2CPayload.MAX_PLAYER_IDS) {
                break;
            }
            // A Raven Form body is never revealed (plan §2.6). / 化鸦留下的本体永不显示（计划 §2.6）。
            if (BlackRavenCrowForm.isHiddenBody(other)) {
                continue;
            }
            if (BlindKitRules.isCaneTarget(other == blind, GameFunctions.isPlayerPlayingAndAlive(other),
                    other.isSpectator(), WraithStateService.isActive(other),
                    NoellesTaotieSeekerBridge.isSwallowed(other), other.squaredDistanceTo(blind))) {
                ids.add(other.getId());
            }
        }
        return ids.toIntArray();
    }

    private static void send(ServerPlayerEntity blind, float radius, int durationTicks, int[] players) {
        BlindPulseSender.send(blind, new BlindPulseS2CPayload(
                (float) blind.getX(), (float) blind.getBodyY(0.5D), (float) blind.getZ(), radius,
                (short) Math.min(Short.MAX_VALUE, Math.max(0, durationTicks)), BlindPulseS2CPayload.CANE,
                BlindPulseS2CPayload.NO_EMITTER, players));
    }

    private static int remainingItemCooldown(ServerPlayerEntity player, Item item) {
        return ExactItemCooldowns.remainingTicks(player, item);
    }
}
