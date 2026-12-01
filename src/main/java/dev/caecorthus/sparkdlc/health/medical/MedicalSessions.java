package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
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
 * player; a new click replaces it), ticked at the end of every server tick: a timed use applies when its use time is
 * up, a medkit makes a step every {@link MedicalRules#MEDKIT_STEP_TICKS} ticks ({@link MedicalTreatments#medkitTick})
 * until it says the treatment is over. Whatever a use spends on the cursor stack (damage, or the stack removed) is
 * synced to the client at once.
 *
 * <p><b>Cancellation</b> (exactly what {@link MedicalTreatC2SPayload} documents for the client): the cursor stack is
 * no longer the very stack the session started with (put down, swapped, or the screen closed, which returns the
 * cursor item), or is empty, or its item changed; the player is no longer one the body pool covers
 * ({@link BodyDamageService#applies}: health mode off, round over, dead) or is a spectator; the player left. A
 * cancelled timed use spends nothing; a player who put the item down or closed the screen is told "interrupted".</p>
 *
 * 在背包中开始的医疗使用（所有者 2026-12-01）：玩家把医疗物品拿在光标上，点击装备肖像上的一个身体部位，发出
 * {@link MedicalTreatC2SPayload}。物品从光标读取（{@code player.currentScreenHandler.getCursorStack()}），绝不取自数据包。即时种类
 * 立即生效（{@link MedicalTreatments#apply}）；计时种类与急救包先判定，再作为会话进行（每名玩家一个；新的点击会替换它），在每个
 * 服务端刻结束时推进：计时使用在使用时间到时生效，急救包每 {@link MedicalRules#MEDKIT_STEP_TICKS} 刻做一步
 * （{@link MedicalTreatments#medkitTick}），直到它表示治疗结束。使用在光标物品堆上的任何消耗（损耗，或物品被移除）都立即同步给
 * 客户端。
 *
 * <p><b>取消</b>（与 {@link MedicalTreatC2SPayload} 为客户端写明的完全一致）：光标物品堆不再是会话开始时的那一个实例（被放下、
 * 被交换，或界面被关闭——关闭会归还光标物品），或已为空，或其物品变了；玩家不再被部位血量池覆盖（{@link BodyDamageService#applies}：
 * 血量模式关闭、对局结束、死亡）或成了旁观者；玩家离开。被取消的计时使用不消耗任何东西；放下物品或关闭界面的玩家会看到“治疗被
 * 打断”。</p>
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
    }

    /**
     * What a {@link MedicalTreatC2SPayload} asks for: a use of the cursor's medical item on {@code part}. Replaces any
     * session of {@code player}; nothing when the cursor holds no medical item.
     * {@link MedicalTreatC2SPayload} 的请求：把光标上的医疗物品用在 {@code part} 上。替换 {@code player} 已有的会话；光标上没有
     * 医疗物品时不做任何事。
     */
    public static void start(ServerPlayerEntity player, BodyPart part) {
        SESSIONS.remove(player.getUuid());
        ScreenHandler handler = player.currentScreenHandler;
        ItemStack cursor = handler.getCursorStack();
        MedicalKind kind = MedicalTreatments.kindOf(cursor);
        if (kind == null) {
            return;
        }
        if (kind.instant()) {
            MedicalTreatments.apply(player, cursor, kind, part);
            syncCursor(handler, cursor);
            return;
        }
        if (MedicalTreatments.check(player, cursor, kind, part).ok()) {
            SESSIONS.put(player.getUuid(), new Session(player, handler, cursor, cursor.getItem(), kind, part));
        }
    }

    /** Whether {@code player} has a running session. / {@code player} 是否有进行中的会话。 */
    public static boolean isRunning(ServerPlayerEntity player) {
        return SESSIONS.containsKey(player.getUuid());
    }

    /** Ends {@code player}'s session, if any, silently. / 静默结束 {@code player} 的会话（如有）。 */
    public static void cancel(ServerPlayerEntity player) {
        SESSIONS.remove(player.getUuid());
    }

    private static void tick(MinecraftServer server) {
        Iterator<Session> sessions = SESSIONS.values().iterator();
        while (sessions.hasNext()) {
            Session session = sessions.next();
            if (!session.advance(server)) {
                sessions.remove();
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
                if (ticks % MedicalRules.MEDKIT_STEP_TICKS != 0) {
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
