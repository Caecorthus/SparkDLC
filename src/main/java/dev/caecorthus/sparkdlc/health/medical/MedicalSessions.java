package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Medical uses started in the inventory (owner 2026-12-01): the player holds a medical item on the cursor and clicks a
 * body part of the 装备 portrait, which sends {@link MedicalTreatC2SPayload}. The item is read from the cursor
 * ({@code player.currentScreenHandler.getCursorStack()}), never from the payload. An instant kind acts at once
 * ({@link MedicalTreatments#apply}); a timed kind or a medkit is first checked, then runs as a session (one per
 * player; a new click replaces it, and a session and a hand use of a medical item never run together: whichever starts
 * ends the other), ticked at the end of every server tick: a timed use applies when its use time is
 * up, a medkit makes a step every {@link MedicalRules#MEDKIT_STEP_TICKS} ticks after the tick the click arrived in
 * ({@link MedicalTreatments#medkitTick}) until it says the treatment is over. Both keep the timing of the same item
 * held in the hand (a timed use applies at the end of tick {@code T + useTicks - 1}, a medkit steps at {@code T + 20},
 * {@code T + 40}, … for a click handled in tick {@code T}). Whatever a use spends on the cursor stack (damage, or the stack removed) is
 * synced to the client at once. While a session runs its kind is in the player's {@link MedicalUseComponent}, synced to
 * the player and to everyone tracking them: the others see the treating pose and the player's own client slows them
 * as for an item use ({@link MedicalUse}); it is cleared in the tick the session ends, by whatever path.
 *
 * <p><b>Cancellation</b> (exactly what {@link MedicalTreatC2SPayload} documents for the client): the cursor stack is
 * no longer the very stack the session started with (put down, swapped, or the screen closed, which returns the
 * cursor item), or is empty, or its item changed; the player is no longer one the body pool covers
 * ({@link BodyDamageService#applies}: health mode off, round over, dead) or is a spectator; the player left; a stun,
 * daze or any other lock that cancels an item use ({@link #interrupt}: every {@code clearActiveItem} that is not
 * vanilla's own end of a use, through {@code LivingEntityMedicalUseLockMixin}, and the lock sites that clear a use only
 * while one runs, which call it themselves), as such a lock cancels the same item held in the hand (owner: a stun
 * interrupts a use); and, for a surgery kit only, its user moving ({@link MedicalUse#interruptSurgery}, owner
 * 2026-12-02). A cancelled timed use spends nothing; a player who put the item down, closed the screen, was locked or
 * moved during a surgery is told "interrupted".</p>
 *
 * 在背包中开始的医疗使用（所有者 2026-12-01）：玩家把医疗物品拿在光标上，点击装备肖像上的一个身体部位，发出
 * {@link MedicalTreatC2SPayload}。物品从光标读取（{@code player.currentScreenHandler.getCursorStack()}），绝不取自数据包。即时种类
 * 立即生效（{@link MedicalTreatments#apply}）；计时种类与急救包先判定，再作为会话进行（每名玩家一个；新的点击会替换它，会话与手持的医疗
 * 物品使用绝不同时进行：后开始的结束先前的），在每个
 * 服务端刻结束时推进：计时使用在使用时间到时生效，急救包自点击到达的那一刻起每 {@link MedicalRules#MEDKIT_STEP_TICKS} 刻做一步
 * （{@link MedicalTreatments#medkitTick}），直到它表示治疗结束。两者都与手持同一物品的时机一致（点击在第 {@code T} 刻处理时，计时
 * 使用在第 {@code T + useTicks - 1} 刻结束时生效，急救包在 {@code T + 20}、{@code T + 40}……刻各做一步）。使用在光标物品堆上的任何消耗（损耗，或物品被移除）都立即同步给
 * 客户端。会话进行期间，其种类保存在玩家的 {@link MedicalUseComponent} 中，同步给本人及所有正在追踪该玩家的玩家：其他人看到治疗
 * 姿势，本人的客户端则像物品使用那样让玩家减速（{@link MedicalUse}）；会话无论以何种方式结束，它都在那一刻被清除。
 *
 * <p><b>取消</b>（与 {@link MedicalTreatC2SPayload} 为客户端写明的完全一致）：光标物品堆不再是会话开始时的那一个实例（被放下、
 * 被交换，或界面被关闭——关闭会归还光标物品），或已为空，或其物品变了；玩家不再被部位血量池覆盖（{@link BodyDamageService#applies}：
 * 血量模式关闭、对局结束、死亡）或成了旁观者；玩家离开；眩晕、饕餮眩晕或任何取消物品使用的锁定（{@link #interrupt}：经由
 * {@code LivingEntityMedicalUseLockMixin}，凡不是原版自身结束使用的 {@code clearActiveItem}；以及只在使用进行时才清除使用的锁定点，
 * 它们自行调用），与这类锁定取消手持的同一物品一致（所有者：眩晕会打断使用）；以及仅对手术包而言，使用者移动
 * （{@link MedicalUse#interruptSurgery}，所有者 2026-12-02）。被取消的计时使用不消耗任何东西；放下物品、关闭界面、被锁定或在手术中
 * 移动的玩家会看到“治疗被打断”。</p>
 */
public final class MedicalSessions {
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static boolean registered;

    private MedicalSessions() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(MedicalSessions::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SESSIONS.remove(handler.player.getUuid());
            MedicalTreatments.forget(handler.player);
        });
    }

    /**
     * What a {@link MedicalTreatC2SPayload} asks for: a use of the cursor's medical item on {@code part}. Replaces any
     * session of {@code player}; nothing when the cursor holds no medical item. One treatment per player: a medical
     * item the player is still holding the use key on (vanilla keeps an item use running under an open screen) is
     * replaced the same way, silently ({@link #endHandUse}).
     * {@link MedicalTreatC2SPayload} 的请求：把光标上的医疗物品用在 {@code part} 上。替换 {@code player} 已有的会话；光标上没有
     * 医疗物品时不做任何事。每名玩家同时只有一次治疗：玩家仍在按住使用的医疗物品（原版在界面打开时不会结束物品使用）同样被静默替换
     * （{@link #endHandUse}）。
     */
    public static void start(ServerPlayerEntity player, BodyPart part) {
        drop(player);
        ScreenHandler handler = player.currentScreenHandler;
        ItemStack cursor = handler.getCursorStack();
        MedicalKind kind = MedicalTreatments.kindOf(cursor);
        if (kind == null) {
            return;
        }
        // Treating from the inventory is an item use: a registered weapon-action block (the Decree Mage's 禁止使用物品,
        // the Handcuffs) refuses it and tells the player.
        // 在背包中治疗也是使用物品：已登记的武器动作封锁（律令法师的“禁止使用物品”、手铐）会拒绝它并提示玩家。
        if (dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi.refusesWeaponActionByRule(player, cursor)) {
            return;
        }
        endHandUse(player);
        if (kind.instant()) {
            MedicalTreatments.apply(player, cursor, kind, part);
            syncCursor(handler, cursor);
            return;
        }
        if (MedicalTreatments.check(player, cursor, kind, part).ok()) {
            SESSIONS.put(player.getUuid(), new Session(player, handler, cursor, cursor.getItem(), kind, part));
            MedicalUseComponent.KEY.get(player).setSessionKind(kind);
        }
    }

    /**
     * Ends the medical item use {@code player} runs in the hand, if any, silently, as a new click replaces a session:
     * the hold is cleared with no "interrupted" (no {@code onStoppedUsing}), a medkit forgets its part, a timed item
     * spends nothing. A use of any other item is left alone. The owner's client follows through the synced living
     * flags. The other direction is {@link #cancel}, which every medical item calls before its hand use begins
     * ({@code AbstractMedicalItem#beginHandUse}).
     * 静默结束 {@code player} 手中正在进行的医疗物品使用（如有），与新的点击替换会话一致：清除按住而不提示“治疗被打断”（不触发
     * {@code onStoppedUsing}），急救包忘记正在处理的部位，计时物品不消耗任何东西。其他物品的使用不受影响。本人的客户端随同步的生物
     * 标志位跟随结束。反方向是 {@link #cancel}：每个医疗物品在手持使用开始前都会调用它（{@code AbstractMedicalItem#beginHandUse}）。
     */
    private static void endHandUse(ServerPlayerEntity player) {
        if (player.isUsingItem() && MedicalTreatments.kindOf(player.getActiveItem()) != null) {
            player.clearActiveItem();
        }
    }

    /** Whether {@code player} has a running session. / {@code player} 是否有进行中的会话。 */
    public static boolean isRunning(ServerPlayerEntity player) {
        return SESSIONS.containsKey(player.getUuid());
    }

    /** Ends {@code player}'s session, if any, silently. / 静默结束 {@code player} 的会话（如有）。 */
    public static void cancel(ServerPlayerEntity player) {
        drop(player);
    }

    /**
     * A lock that cancels item uses (stun, daze, freeze, session, feign …) hit {@code player}: ends their session, if
     * any, and says "interrupted". Called for every cancelled item use ({@code LivingEntityMedicalUseLockMixin}) and by
     * the lock sites that clear an item use only while one runs, since an inventory use runs with no item use.
     * 取消物品使用的锁定（眩晕、饕餮眩晕、定身、会话、假死……）作用于 {@code player}：结束其会话（如有）并提示“治疗被打断”。每次被
     * 取消的物品使用都会调用（{@code LivingEntityMedicalUseLockMixin}），只在使用进行时才清除使用的锁定点也会自行调用，因为背包中的
     * 使用并不是一次物品使用。
     */
    public static void interrupt(ServerPlayerEntity player) {
        if (drop(player)) {
            MedicalTreatments.sendInterrupted(player);
        }
    }

    /**
     * Removes {@code player}'s session, if any: the medkit forgets its part and the synced kind is cleared, so the
     * treating pose and the use slowdown end in the same tick. Returns whether there was one.
     * 移除 {@code player} 的会话（如有）：急救包忘记正在处理的部位，已同步的种类被清除，因此治疗姿势与使用减速在同一刻结束。返回
     * 是否存在会话。
     */
    private static boolean drop(ServerPlayerEntity player) {
        if (SESSIONS.remove(player.getUuid()) == null) {
            return false;
        }
        ended(player);
        return true;
    }

    /** What every end of a session does to its player. / 会话无论如何结束都要对其玩家做的事。 */
    private static void ended(ServerPlayerEntity player) {
        MedicalTreatments.endTreatment(player);
        MedicalUseComponent.KEY.get(player).setSessionKind(null);
    }

    private static void tick(MinecraftServer server) {
        Iterator<Session> sessions = SESSIONS.values().iterator();
        while (sessions.hasNext()) {
            Session session = sessions.next();
            if (!session.advance(server)) {
                sessions.remove();
                ended(session.player);
            }
        }
    }

    /** Sends a changed cursor stack now (and an emptied one as empty). / 立即发送变化了的光标物品堆（用尽时发送空）。 */
    private static void syncCursor(ScreenHandler handler, ItemStack cursor) {
        if (cursor.isEmpty() && handler.getCursorStack() == cursor) {
            handler.setCursorStack(ItemStack.EMPTY);
        }
        handler.sendContentUpdates();
    }

    private static final class Session {
        private final ServerPlayerEntity player;
        private final ScreenHandler handler;
        private final ItemStack stack;
        private final Item item;
        private final MedicalKind kind;
        private final BodyPart part;
        private int ticks;

        Session(ServerPlayerEntity player, ScreenHandler handler, ItemStack stack, Item item, MedicalKind kind,
                BodyPart part) {
            this.player = player;
            this.handler = handler;
            this.stack = stack;
            this.item = item;
            this.kind = kind;
            this.part = part;
        }

        /** One tick; false when the session is over. / 推进一刻；会话结束时返回 false。 */
        boolean advance(MinecraftServer server) {
            if (player.isRemoved() || server.getPlayerManager().getPlayer(player.getUuid()) != player
                    || !BodyDamageService.applies(player) || player.isSpectator()) {
                return false;
            }
            if (player.currentScreenHandler != handler || handler.getCursorStack() != stack || stack.isEmpty()
                    || stack.getItem() != item) {
                MedicalTreatments.sendInterrupted(player);
                return false;
            }
            ticks++;
            if (kind.continuous()) {
                // ticks - 1 whole ticks have passed since the click's tick, as the hand's hold counts them (MedkitItem).
                // 自点击所在的那一刻起已经过 ticks - 1 个完整刻，与手持按住的计数方式相同（MedkitItem）。
                int held = ticks - 1;
                if (held <= 0 || held % MedicalRules.MEDKIT_STEP_TICKS != 0) {
                    return true;
                }
                boolean goesOn = MedicalTreatments.medkitTick(player, stack, kind, part);
                syncCursor(handler, stack);
                return goesOn;
            }
            if (ticks < kind.useTicks()) {
                return true;
            }
            MedicalTreatments.apply(player, stack, kind, part);
            syncCursor(handler, stack);
            return false;
        }
    }
}
