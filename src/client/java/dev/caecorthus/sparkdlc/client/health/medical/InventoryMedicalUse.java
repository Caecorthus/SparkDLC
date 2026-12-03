package dev.caecorthus.sparkdlc.client.health.medical;

import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitPainter;
import dev.caecorthus.sparkdlc.client.inventory.EquipmentPanelPainter;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenZones;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.medical.MedicalBodyState;
import dev.caecorthus.sparkdlc.health.medical.MedicalCheck;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.health.medical.MedicalRules;
import dev.caecorthus.sparkdlc.health.medical.MedicalTreatC2SPayload;
import dev.caecorthus.sparkdlc.health.medical.MedicalTreatments;
import dev.caecorthus.sparkdlc.health.medical.MedicalUse;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import org.jetbrains.annotations.Nullable;

/**
 * The client half of using a medical item on a body part from the in-round inventory (owner 2026-12-01; spec "Use
 * flow", "Client inventory"). With a medical stack ({@code MedicalItem}) on the cursor and the health mode on, a left
 * press on a part of the 装备 portrait (not on an armour or headset well) sends {@link MedicalTreatC2SPayload} instead
 * of a slot click; the screen mixin then swallows the matching release, so the cursor stack neither moves nor drops.
 * The server reads the cursor itself and decides; nothing here applies anything.
 *
 * <p><b>The progress follows the server's session.</b> No packet answers the click, but the kind of the session the
 * server runs is synced ({@link MedicalUse#sessionKind}, {@code sparkdlc:medical_use}), and that is what ends the
 * progress shown here; the client's own tick count only fills the ring. A click first drops the shown use (the server
 * replaces its session), then shows one only when the server would start a session: the same {@link MedicalRules#check}
 * on {@link MedicalBodyState#of} with the cursor's uses, plus the item cooling down. From then on:
 * <ul>
 *   <li>the ring of a timed use fills by client ticks counted from the click and then stays full (a medkit pulses)
 *   for as long as the server's session runs, so a server slower than 20 TPS never shows a finished ring over a use
 *   that is not finished;</li>
 *   <li>it ends once no session of its kind has been synced for {@link #SESSION_GONE_TICKS} ticks after one was seen:
 *   the server applied the use, ran out of steps, or cancelled it (a stun or daze the client cannot see, or a
 *   surgery whose user moved);</li>
 *   <li>it is hidden {@link #SESSION_GRACE_TICKS} ticks after the click while no session of its kind has been
 *   synced: the server refused the click or its payload locks dropped it (safe time, stun, …), so nothing is running;
 *   should the session still show up after that (a slow connection), the ring comes back;</li>
 *   <li>it ends at once, as before, on what the client itself can see end the session: a slot click changed the
 *   cursor stack (the client predicts every click exactly as the server runs it, so the instance changes on both
 *   sides or on neither), the cursor is empty or holds another item, the screen's handler changed or the screen was
 *   removed, the health mode is off or the player is no longer playing and alive, or is a spectator.</li>
 * </ul>
 * A new cursor instance that only the server's resend of the same stack made (after each spent use) is adopted, not a
 * cancel.</p>
 *
 * 在局内背包中把医疗物品用在身体部位上的客户端部分（所有者 2026-12-01；规范“Use flow”“Client inventory”）。光标上是医疗物品
 * （{@code MedicalItem}）且血量模式开启时，在“装备”正面像的部位上（不是护甲或耳机凹槽）按下左键会发送 {@link MedicalTreatC2SPayload}
 * 而不是槽位点击；界面 mixin 随后吞掉对应的松开，因此光标物品既不移动也不掉落。服务端自己读取光标并作出判定；这里不应用任何东西。
 *
 * <p><b>进度跟随服务端的会话。</b>点击没有回应的数据包，但服务端进行中会话的种类是同步的（{@link MedicalUse#sessionKind}，
 * {@code sparkdlc:medical_use}），这里显示的进度正是由它结束；客户端自己的刻数只用于填充进度环。一次点击先丢弃正在显示的使用
 * （服务端替换其会话），只有在服务端会开始会话时才显示新的：同样的 {@link MedicalRules#check}（基于 {@link MedicalBodyState#of}
 * 与光标物品的剩余次数），另加物品冷却。此后：
 * <ul>
 *   <li>计时使用的进度环按自点击起的客户端刻数填充，填满后保持（急救包则脉动），直到服务端的会话结束，因此服务端低于 20 TPS 时
 *   不会在尚未完成的使用上显示已完成的环；</li>
 *   <li>见到过同种类的会话之后，连续 {@link #SESSION_GONE_TICKS} 刻没有同步到该种类的会话即结束：服务端已执行、已无步骤可做，
 *   或取消了它（客户端看不到的眩晕或饕餮眩晕，或使用者在手术中移动）；</li>
 *   <li>点击后 {@link #SESSION_GRACE_TICKS} 刻仍没有同步到该种类的会话时隐藏：服务端拒绝了点击，或数据包被其数据包锁
 *   （安全时间、眩晕等）丢弃，因此什么也没有在进行；此后会话若仍然出现（连接较慢），进度环会重新显示；</li>
 *   <li>客户端自己能看到会话结束的情况，仍像以前一样立即结束：某次槽位点击改变了光标物品堆（客户端对每次点击的预测与服务端的
 *   执行完全一致，因此实例要么两端都变、要么都不变），光标为空或换了物品，界面的处理器变了或界面被移除，血量模式关闭，或玩家
 *   不再在局且存活，或成了旁观者。</li>
 * </ul>
 * 仅由服务端重发同一物品堆（每用掉一次之后）造成的新光标实例会被接纳，不算取消。</p>
 */
public final class InventoryMedicalUse {
    /**
     * How long after the click the progress is shown before a session of the clicked kind has shown up in the sync (a
     * refused or dropped click starts none): half a second, room for an ordinary round trip.
     * 点击之后，在所点种类的会话出现在同步中之前，进度最多显示多久（被拒绝或被丢弃的点击不会开始会话）：半秒，足够一次普通的往返。
     */
    public static final int SESSION_GRACE_TICKS = 10;
    /**
     * How many ticks in a row the synced session must be gone before a use that was seen running counts as ended. One
     * tick is not enough: a click that replaces a session of the same kind is synced as "none" and then the kind
     * again, and a client tick may fall between the two.
     * 已见到在进行的使用，要连续多少刻同步中都没有会话才算结束。一刻不够：替换同种类会话的点击会先同步“没有”再同步该种类，客户端
     * 的一刻可能正好落在两者之间。
     */
    public static final int SESSION_GONE_TICKS = 2;

    private static @Nullable Running running;

    private InventoryMedicalUse() {
    }

    /**
     * What a running use shows: the part, whether it is a medkit (a pulse, no end), and the ticks since the click with
     * the partial tick added.
     * 进行中的使用显示的内容：部位、是否为急救包（脉动、没有终点），以及自点击起的刻数（加上不足一刻的部分）。
     */
    public record Progress(BodyPart part, MedicalKind kind, float elapsedTicks) {
        /**
         * The fraction of a timed use's ring that is filled, 1 once its use time has passed on the client (the ring
         * then waits, full, for the server to end the session); 1 for a medkit.
         * 计时使用的进度环已填充的比例；客户端上使用时间已过后为 1（此后进度环保持填满，等待服务端结束会话）；急救包为 1。
         */
        public float fraction() {
            return kind.continuous() ? 1.0F : MedicalProgressRules.fraction(elapsedTicks, kind.useTicks());
        }
    }

    /** The medical kind of the cursor stack, or null. / 光标物品堆的医疗种类；没有则为 null。 */
    public static @Nullable MedicalKind cursorKind(ScreenHandler handler) {
        return MedicalTreatments.kindOf(handler.getCursorStack());
    }

    /**
     * The 装备 portrait part of {@code screen} under the mouse, or null: no 装备 panel, health mode off, outside the
     * portrait, or over an armour or headset well.
     * {@code screen} 的“装备”正面像上鼠标下的部位；没有“装备”面板、血量模式关闭、不在正面像上或位于护甲或耳机凹槽上时为 null。
     */
    public static @Nullable BodyPart portraitPartAt(Screen screen, PlayerEntity player, double mouseX, double mouseY) {
        InventoryScreenLayout.EquipmentPanel panel = equipmentOf(screen);
        if (panel == null || !HealthModeComponent.isEnabled(player.getWorld()) || inWell(panel, mouseX, mouseY)) {
            return null;
        }
        return EquipmentPanelPainter.partAt(panel, BodyPortraitPainter.Portrait.of(player, false).slim(), mouseX,
                mouseY);
    }

    /** The 装备 panel {@code screen} shows, or null. / {@code screen} 显示的“装备”面板；没有则为 null。 */
    public static InventoryScreenLayout.@Nullable EquipmentPanel equipmentOf(Screen screen) {
        if (!LimitedInventoryArmorSlots.gateOf(screen)) {
            return null;
        }
        InventoryScreenLayout.Result layout = InventoryScreenZones.layoutOf(screen);
        return layout == null ? null : layout.equipment();
    }

    /**
     * What a click with the cursor stack on {@code part} would get from the server when it arrives: {@link
     * MedicalRules#check} on the player's own state, or {@link MedicalCheck#NOT_READY} while the item cools down.
     * 光标物品点在 {@code part} 上、数据包到达时服务端的答复：基于玩家自身状态的 {@link MedicalRules#check}，物品冷却中时为
     * {@link MedicalCheck#NOT_READY}。
     */
    public static MedicalCheck predict(PlayerEntity player, ItemStack stack, MedicalKind kind, BodyPart part) {
        MedicalCheck answer = MedicalRules.check(kind, MedicalBodyState.of(player), part,
                MedicalTreatments.usesLeft(stack, kind));
        if (answer.ok() && player.getItemCooldownManager().isCoolingDown(stack.getItem())) {
            return MedicalCheck.NOT_READY;
        }
        return answer;
    }

    /**
     * A mouse press on {@code screen}: true when it was a medical use (the payload is sent; the caller swallows the
     * press and its release), false to leave it to the screen.
     * {@code screen} 上的一次鼠标按下：是医疗使用时返回 true（数据包已发送；调用方吞掉此次按下及其松开），否则返回 false 交给界面。
     */
    public static boolean press(Screen screen, ScreenHandler handler, PlayerEntity player, double mouseX,
                                double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        ItemStack cursor = handler.getCursorStack();
        MedicalKind kind = MedicalTreatments.kindOf(cursor);
        if (kind == null) {
            return false;
        }
        BodyPart part = portraitPartAt(screen, player, mouseX, mouseY);
        if (part == null) {
            return false;
        }
        ClientPlayNetworking.send(MedicalTreatC2SPayload.of(part));
        // The server drops the running session before it looks at the new click. / 服务端先丢弃进行中的会话，再处理新点击。
        running = null;
        if (!kind.instant() && predict(player, cursor, kind, part).ok()) {
            running = new Running(handler, cursor, cursor.getItem(), kind, part);
        }
        return true;
    }

    /**
     * One client tick of the open screen: advances the running use, or ends it when the client can see it end or the
     * server's synced session says so (class comment).
     * 打开的界面的一个客户端刻：推进进行中的使用；客户端自己能看到它结束，或服务端同步的会话表明它已结束时，则结束它（见类注释）。
     */
    public static void tick(ScreenHandler handler, @Nullable PlayerEntity player) {
        Running use = running;
        if (use == null) {
            return;
        }
        if (player == null || !use.stillRuns(handler, player)
                || !use.followSession(MedicalUse.sessionKind(player))) {
            running = null;
        }
    }

    /**
     * Before a slot click of the screen is predicted: adopt a cursor instance the server resent.
     * 在界面的一次槽位点击被预测之前：接纳服务端重发的光标实例。
     */
    public static void beforeSlotClick(ScreenHandler handler) {
        Running use = running;
        if (use != null && use.handler == handler) {
            use.adoptResend(handler.getCursorStack());
        }
    }

    /**
     * After a slot click was predicted: a cursor stack that is no longer the same instance, or is empty, ends the use,
     * as the server's session ends on the same click.
     * 槽位点击预测之后：光标物品堆不再是同一实例或已为空时结束使用，与服务端会话在同一次点击上结束一致。
     */
    public static void afterSlotClick(ScreenHandler handler) {
        Running use = running;
        if (use != null && (use.handler != handler || handler.getCursorStack() != use.stack
                || use.stack.isEmpty())) {
            running = null;
        }
    }

    /** The screen was removed (closed or replaced). / 界面被移除（关闭或被替换）。 */
    public static void clear() {
        running = null;
    }

    /**
     * The running use shown on {@code handler}'s screen, or null.
     * 在 {@code handler} 的界面上显示的进行中使用；没有则为 null。
     */
    public static @Nullable Progress progress(ScreenHandler handler, float tickDelta) {
        Running use = running;
        if (use == null || use.handler != handler || !use.shown()) {
            return null;
        }
        return new Progress(use.part, use.kind, use.ticks + tickDelta);
    }

    /** Whether ({@code x}, {@code y}) is in an armour or the headset well. / 该点是否在护甲凹槽或耳机凹槽内。 */
    private static boolean inWell(InventoryScreenLayout.EquipmentPanel panel, double x, double y) {
        for (InventoryScreenLayout.Point well : panel.armourWells()) {
            if (inWell(well, x, y)) {
                return true;
            }
        }
        return inWell(panel.headsetWell(), x, y);
    }

    private static boolean inWell(InventoryScreenLayout.Point well, double x, double y) {
        return x >= well.x() && x < well.x() + ExpressUi.WELL_SIZE && y >= well.y()
                && y < well.y() + ExpressUi.WELL_SIZE;
    }

    private static final class Running {
        private final ScreenHandler handler;
        private final Item item;
        private final MedicalKind kind;
        private final BodyPart part;
        private ItemStack stack;
        /** Client ticks since the click: the fill of the ring, nothing else. / 自点击起的客户端刻数：只用于进度环的填充。 */
        private int ticks;
        /** Whether a session of this kind was ever synced since the click. / 点击之后是否同步到过该种类的会话。 */
        private boolean seen;
        /** Ticks in a row without a synced session of this kind. / 连续没有同步到该种类会话的刻数。 */
        private int gone;

        Running(ScreenHandler handler, ItemStack stack, Item item, MedicalKind kind, BodyPart part) {
            this.handler = handler;
            this.stack = stack;
            this.item = item;
            this.kind = kind;
            this.part = part;
        }

        /** A resent copy of the same stack replaces the remembered instance. / 同一物品堆的重发副本替换记住的实例。 */
        void adoptResend(ItemStack cursor) {
            if (cursor != stack && !cursor.isEmpty() && cursor.getItem() == item) {
                stack = cursor;
            }
        }

        /**
         * One tick against the server's synced session kind ({@code synced}, null: none): false when the use is over,
         * that is when the session it followed is gone (class comment). A use whose session has not appeared yet goes
         * on waiting for it, unseen once the grace is over ({@link #shown}).
         * 对照服务端同步的会话种类（{@code synced}，null 表示没有）走过一刻：使用已结束（即它所跟随的会话已消失，见类注释）时返回
         * false。会话尚未出现的使用继续等待，宽限期过后不再显示（{@link #shown}）。
         */
        boolean followSession(@Nullable MedicalKind synced) {
            ticks++;
            if (synced == kind) {
                seen = true;
                gone = 0;
                return true;
            }
            gone++;
            return !seen || gone < SESSION_GONE_TICKS;
        }

        /**
         * Whether the progress is drawn: from the click until the grace is over, and for as long as a session was seen.
         * 是否绘制进度：自点击起到宽限期结束，以及见到会话之后的整个期间。
         */
        boolean shown() {
            return seen || ticks < SESSION_GRACE_TICKS;
        }

        boolean stillRuns(ScreenHandler current, PlayerEntity player) {
            if (player.currentScreenHandler != handler || current != handler) {
                return false;
            }
            ItemStack cursor = handler.getCursorStack();
            adoptResend(cursor);
            if (cursor != stack || cursor.isEmpty() || cursor.getItem() != item) {
                return false;
            }
            MedicalBodyState state = MedicalBodyState.of(player);
            return state.healthMode() && state.eligible();
        }
    }
}
