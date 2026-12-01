package dev.caecorthus.sparkdlc.client.health.medical;

import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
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
 * <p><b>Prediction.</b> No packet answers the click, so a timed kind or a medkit is followed here from the client's
 * own state, by exactly the rules {@link MedicalTreatC2SPayload} documents. A click first drops the running use (the
 * server replaces its session), then starts one only when the server would start a session: the same
 * {@link MedicalRules#check} on {@link MedicalBodyState#of} with the cursor's uses, plus the item cooling down. It
 * counts client ticks from the click. It ends when a timed use's time is up; when a medkit's check on its part no
 * longer passes (the server's step leaves nothing it would do); when a slot click changed the cursor stack (the
 * client predicts every click exactly as the server runs it, so the instance changes on both sides or on neither);
 * when the cursor is empty or holds another item; when the screen's handler changed or the screen was removed; when the
 * health mode is off or the player is no longer playing and alive, or is a spectator. A new cursor instance that only
 * the server's resend of the same stack made (after each spent use) is adopted, not a cancel. A payload the server's
 * payload locks drop (safe time, stun, …) is not visible to the client, so the progress may show for it; nor is a
 * stun or daze that ends a running session on the server (the server says "interrupted").</p>
 *
 * 在局内背包中把医疗物品用在身体部位上的客户端部分（所有者 2026-12-01；规范“Use flow”“Client inventory”）。光标上是医疗物品
 * （{@code MedicalItem}）且血量模式开启时，在“装备”正面像的部位上（不是护甲或耳机凹槽）按下左键会发送 {@link MedicalTreatC2SPayload}
 * 而不是槽位点击；界面 mixin 随后吞掉对应的松开，因此光标物品既不移动也不掉落。服务端自己读取光标并作出判定；这里不应用任何东西。
 *
 * <p><b>预测。</b>点击没有回应的数据包，因此计时种类与急救包在这里按客户端自身的状态、严格依照 {@link MedicalTreatC2SPayload}
 * 写明的规则跟随。一次点击先丢弃进行中的使用（服务端替换其会话），只有在服务端会开始会话时才开始新的：同样的
 * {@link MedicalRules#check}（基于 {@link MedicalBodyState#of} 与光标物品的剩余次数），另加物品冷却。自点击起按客户端刻计数。
 * 以下情况结束：计时使用时间到；急救包在其部位上的判定不再通过（服务端那一步之后已无事可做）；某次槽位点击改变了光标物品堆（客户端
 * 对每次点击的预测与服务端的执行完全一致，因此实例要么两端都变、要么都不变）；光标为空或换了物品；界面的处理器变了或界面被移除；
 * 血量模式关闭，或玩家不再在局且存活，或成了旁观者。仅由服务端重发同一物品堆（每用掉一次之后）造成的新光标实例会被接纳，不算取消。
 * 被服务端数据包锁（安全时间、眩晕等）丢弃的数据包客户端看不到，因此这种情况下仍可能显示进度；在服务端结束进行中会话的眩晕或
 * 饕餮眩晕同样看不到（服务端会提示“治疗被打断”）。</p>
 */
public final class InventoryMedicalUse {
    private static @Nullable Running running;

    private InventoryMedicalUse() {
    }

    /**
     * What a running use shows: the part, whether it is a medkit (a pulse, no end), and the ticks since the click with
     * the partial tick added.
     * 进行中的使用显示的内容：部位、是否为急救包（脉动、没有终点），以及自点击起的刻数（加上不足一刻的部分）。
     */
    public record Progress(BodyPart part, MedicalKind kind, float elapsedTicks) {
        /** The fraction done of a timed use; 1 for a medkit. / 计时使用完成的比例；急救包为 1。 */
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
        return EquipmentPanelPainter.partAt(panel, EquipmentPanelPainter.Portrait.of(player, false).slim(), mouseX,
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
     * One client tick of the open screen: advances the running use or ends it (class comment).
     * 打开的界面的一个客户端刻：推进或结束进行中的使用（见类注释）。
     */
    public static void tick(ScreenHandler handler, @Nullable PlayerEntity player) {
        Running use = running;
        if (use == null) {
            return;
        }
        if (player == null || !use.stillRuns(handler, player)) {
            running = null;
            return;
        }
        use.ticks++;
        if (use.kind.continuous()) {
            if (!MedicalRules.check(use.kind, MedicalBodyState.of(player), use.part,
                    MedicalTreatments.usesLeft(use.stack, use.kind)).ok()) {
                running = null;
            }
        } else if (use.ticks >= use.kind.useTicks()) {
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
        if (use == null || use.handler != handler) {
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
        private int ticks;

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
