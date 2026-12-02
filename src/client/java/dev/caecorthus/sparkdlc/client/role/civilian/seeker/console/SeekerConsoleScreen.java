package dev.caecorthus.sparkdlc.client.role.civilian.seeker.console;

import dev.caecorthus.sparkdlc.client.role.civilian.seeker.SeekerClientState;
import dev.caecorthus.sparkdlc.tablet.TabletItemLookup;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerCarState;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerSessionMode;
import dev.caecorthus.sparkdlc.role.civilian.seeker.console.SeekerConsoleDevices;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCarEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCooldowns;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.net.SeekerCarRecallC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.seeker.net.SeekerRemoteOpenC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Language;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Role-owned Seeker Console (keys {@code screen.sparkdlc.seeker_console.*}; never the witch skill panel). Client
 * presentation only: status rows (car, battery, camera count and nearest distance, mark; a distance is shown only while
 * this client tracks the device, since a far device has no range limit and is usually untracked), "Control car" and
 * "View camera" (send {@code seeker_remote_open} and close; "View camera" lets the server pick the default camera; the server
 * opens the possession session and the remote view takes over), "Recall car" (remote, after a confirm step;
 * {@code seeker_car_recall}, 90 s), and "Police network" (only for the tablet: one-shot bypass and
 * vanilla re-use so the tablet opens its own screen). Every enablement is a client prediction shared with quick
 * connect through {@link SeekerDeviceAvailability}; the server validates each packet. The console never pauses and
 * closes itself when the device leaves the inventory, the player no longer holds any device state, the player dies,
 * or a session starts. It opens for whoever holds device state ({@code SeekerConsoleOpener.isLiveOperator}), not for a
 * role.
 * 职业自有的搜寻者控制台（键名 {@code screen.sparkdlc.seeker_console.*}；绝不使用魔女技能面板）。仅客户端展示：
 * 状态行（小车、电量、摄像头数量与最近距离、标记；仅当本客户端追踪到设备时才显示距离，因为远处设备没有距离限制且通常
 * 不被追踪）；“操控小车”“查看摄像头”（发送 {@code seeker_remote_open} 并关闭，
 * “查看摄像头”由服务端选择默认摄像头；由服务端开启附身会话、遥控视角接管）；“回收小车”（远程，二次确认后发送
 * {@code seeker_car_recall}，90 秒）；“警察网络”（仅限平板：一次性旁路后重发原版使用，由平板
 * 打开自己的界面）。所有启用状态都只是客户端预测，经 {@link SeekerDeviceAvailability} 与快速连接共用，
 * 服务端校验每个数据包。控制台不暂停游戏，并在设备离开背包、玩家不再持有任何设备状态、死亡或会话开始时自动关闭。它对任何持有
 * 设备状态的人打开（{@code SeekerConsoleOpener.isLiveOperator}），而不是对某个职业打开。
 */
public class SeekerConsoleScreen extends Screen {
    private static final int MAX_PANEL_WIDTH = 260;
    private static final int PADDING = 8;
    private static final int ROW_HEIGHT = 12;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 4;
    private static final int BORDER_COLOR = 0xFF000000 | SeekerRules.COLOR;
    private static final int PANEL_COLOR = 0xF0181818;
    private static final int TEXT_COLOR = 0xDDDDDD;
    private static final int HINT_COLOR = 0xAAAAAA;
    private static final int WARNING_COLOR = 0xFFB02E;
    private static final int CRITICAL_COLOR = 0xFF4D4D;

    private final Hand hand;
    private boolean confirmingRecall;
    private boolean sent;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int hintY;
    /** Layout-affecting state captured at the last init. / 上次 init 时记录的影响布局的状态。 */
    private int layoutKey;
    private List<OrderedText> confirmLines = List.of();
    @Nullable
    private ButtonWidget driveButton;
    @Nullable
    private ButtonWidget cameraButton;
    @Nullable
    private ButtonWidget recallButton;
    @Nullable
    private ButtonWidget networkButton;
    @Nullable
    private ButtonWidget confirmButton;

    public SeekerConsoleScreen(Hand hand) {
        super(Text.translatable("screen.sparkdlc.seeker_console.title"));
        this.hand = hand;
    }

    public Hand hand() {
        return hand;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void init() {
        driveButton = null;
        cameraButton = null;
        recallButton = null;
        networkButton = null;
        confirmButton = null;
        layoutKey = currentLayoutKey();
        panelWidth = Math.max(1, Math.min(MAX_PANEL_WIDTH, width - 16));
        int innerWidth = Math.max(1, panelWidth - PADDING * 2);
        int statusRows = statusRowCount();
        int statusHeight = statusRows * ROW_HEIGHT;
        int contentHeight;
        if (confirmingRecall) {
            confirmLines = textRenderer.wrapLines(
                    Text.translatable("screen.sparkdlc.seeker_console.recall_confirm"), innerWidth);
            contentHeight = confirmLines.size() * (textRenderer.fontHeight + 2) + BUTTON_GAP + BUTTON_HEIGHT;
        } else {
            int buttons = 4 + (networkVisible() ? 1 : 0);
            contentHeight = buttons * (BUTTON_HEIGHT + BUTTON_GAP) - BUTTON_GAP
                    + (hotbarHintVisible() ? ROW_HEIGHT : 0);
        }
        panelHeight = PADDING + ROW_HEIGHT + 6 + statusHeight + 6 + contentHeight + PADDING;
        panelX = (width - panelWidth) / 2;
        panelY = Math.max(0, (height - panelHeight) / 2);
        int x = panelX + PADDING;
        int y = panelY + PADDING + ROW_HEIGHT + 6 + statusHeight + 6;
        if (confirmingRecall) {
            int buttonY = y + confirmLines.size() * (textRenderer.fontHeight + 2) + BUTTON_GAP;
            int half = Math.max(1, (innerWidth - BUTTON_GAP) / 2);
            confirmButton = addDrawableChild(ButtonWidget.builder(
                    Text.translatable("screen.sparkdlc.seeker_console.confirm"), button -> confirmRecall())
                    .dimensions(x, buttonY, half, BUTTON_HEIGHT).build());
            addDrawableChild(ButtonWidget.builder(
                    Text.translatable("screen.sparkdlc.seeker_console.cancel"), button -> setConfirming(false))
                    .dimensions(x + innerWidth - half, buttonY, half, BUTTON_HEIGHT).build());
        } else {
            driveButton = addDrawableChild(ButtonWidget.builder(
                    Text.translatable("screen.sparkdlc.seeker_console.drive_car"),
                    button -> openRemote(SeekerSessionMode.CAR))
                    .dimensions(x, y, innerWidth, BUTTON_HEIGHT).build());
            y += BUTTON_HEIGHT + BUTTON_GAP;
            cameraButton = addDrawableChild(ButtonWidget.builder(
                    Text.translatable("screen.sparkdlc.seeker_console.view_camera"),
                    button -> openRemote(SeekerSessionMode.CAMERA))
                    .dimensions(x, y, innerWidth, BUTTON_HEIGHT).build());
            y += BUTTON_HEIGHT + BUTTON_GAP;
            recallButton = addDrawableChild(ButtonWidget.builder(
                    Text.translatable("screen.sparkdlc.seeker_console.recall_car"), button -> setConfirming(true))
                    .dimensions(x, y, innerWidth, BUTTON_HEIGHT).build());
            y += BUTTON_HEIGHT + BUTTON_GAP;
            if (networkVisible()) {
                networkButton = addDrawableChild(ButtonWidget.builder(
                        Text.translatable("screen.sparkdlc.seeker_console.network"), button -> openPoliceNetwork())
                        .dimensions(x, y, innerWidth, BUTTON_HEIGHT).build());
                y += BUTTON_HEIGHT + BUTTON_GAP;
            }
            if (hotbarHintVisible()) {
                hintY = y;
                y += ROW_HEIGHT;
            }
            addDrawableChild(ButtonWidget.builder(Text.translatable("screen.sparkdlc.seeker_console.close"),
                    button -> close()).dimensions(x, y, innerWidth, BUTTON_HEIGHT).build());
        }
        refreshButtons();
    }

    @Override
    public void tick() {
        if (client == null) {
            return;
        }
        ClientPlayerEntity player = client.player;
        boolean live = SparkDlcServerConnection.isConfirmedServer() && SeekerConsoleOpener.isLiveOperator(player);
        if (SeekerConsoleRules.shouldAutoClose(live, SeekerConsoleDevices.hasConsoleDevice(player),
                SeekerConsoleOpener.isInSession())) {
            close();
            return;
        }
        if (confirmingRecall && SeekerClientState.carState() != SeekerCarState.DEPLOYED) {
            confirmingRecall = false;
        }
        if (currentLayoutKey() != layoutKey) {
            clearAndInit();
            return;
        }
        refreshButtons();
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0x90000000);
        int right = panelX + panelWidth;
        context.fill(panelX - 1, panelY - 1, right + 1, panelY + panelHeight + 1, BORDER_COLOR);
        context.fill(panelX, panelY, right, panelY + panelHeight, PANEL_COLOR);
        int innerWidth = Math.max(1, panelWidth - PADDING * 2);
        context.drawCenteredTextWithShadow(textRenderer, fit(title, innerWidth),
                panelX + panelWidth / 2, panelY + PADDING, SeekerRules.COLOR);
        ClientPlayerEntity player = client == null ? null : client.player;
        if (player == null) {
            return;
        }
        int y = panelY + PADDING + ROW_HEIGHT + 6;
        for (StatusRow row : statusRows(player)) {
            context.drawTextWithShadow(textRenderer, fit(row.text(), innerWidth),
                    panelX + PADDING, y, row.color());
            y += ROW_HEIGHT;
        }
        y += 6;
        if (confirmingRecall) {
            for (OrderedText line : confirmLines) {
                context.drawTextWithShadow(textRenderer, line, panelX + PADDING, y, WARNING_COLOR);
                y += textRenderer.fontHeight + 2;
            }
        } else if (hotbarHintVisible()) {
            context.drawTextWithShadow(textRenderer,
                    fit(Text.translatable("screen.sparkdlc.seeker_console.hint.hotbar"), innerWidth),
                    panelX + PADDING, hintY + 1, HINT_COLOR);
        }
    }

    // ---- Actions / 动作 ----

    private void openRemote(SeekerSessionMode mode) {
        if (sent || !ClientPlayNetworking.canSend(SeekerRemoteOpenC2SPacket.ID)) {
            return;
        }
        sent = true;
        ClientPlayNetworking.send(SeekerRemoteOpenC2SPacket.of(mode));
        close();
    }

    private void confirmRecall() {
        ClientPlayerEntity player = client == null ? null : client.player;
        if (sent || player == null || recallAvailability() != SeekerConsoleRules.Availability.AVAILABLE
                || !ClientPlayNetworking.canSend(SeekerCarRecallC2SPacket.ID)) {
            return;
        }
        sent = true;
        ClientPlayNetworking.send(new SeekerCarRecallC2SPacket());
        close();
    }

    /**
     * Re-issues the vanilla use once so the tablet opens its own screen; our opener passes because of the bypass.
     * 重发一次原版使用，由平板打开自己的界面；因旁路标记，我们的拦截器会放行。
     */
    private void openPoliceNetwork() {
        if (client == null || client.player == null || client.interactionManager == null || !networkVisible()) {
            return;
        }
        ClientPlayerEntity player = client.player;
        close();
        SeekerConsoleOpener.bypassOnce(hand);
        client.interactionManager.interactItem(player, hand);
    }

    private void setConfirming(boolean confirming) {
        if (confirming && recallAvailability() != SeekerConsoleRules.Availability.AVAILABLE) {
            return;
        }
        confirmingRecall = confirming;
        clearAndInit();
    }

    // ---- State / 状态 ----

    private void refreshButtons() {
        if (driveButton != null) {
            applyAvailability(driveButton, "screen.sparkdlc.seeker_console.drive_car", carAvailability());
        }
        if (cameraButton != null) {
            applyAvailability(cameraButton, "screen.sparkdlc.seeker_console.view_camera", cameraAvailability());
        }
        if (recallButton != null) {
            applyAvailability(recallButton, "screen.sparkdlc.seeker_console.recall_car", recallAvailability());
        }
        if (confirmButton != null) {
            confirmButton.active = !sent && recallAvailability() == SeekerConsoleRules.Availability.AVAILABLE;
        }
        if (networkButton != null) {
            networkButton.active = networkVisible();
        }
    }

    private void applyAvailability(ButtonWidget button, String key, SeekerConsoleRules.Availability availability) {
        button.active = !sent && availability == SeekerConsoleRules.Availability.AVAILABLE;
        MutableText label = Text.translatable(key);
        if (availability == SeekerConsoleRules.Availability.UNAVAILABLE) {
            label.append(" (").append(Text.translatable("screen.sparkdlc.seeker_console.unavailable")).append(")");
        }
        button.setMessage(label);
    }

    private SeekerConsoleRules.Availability carAvailability() {
        return SeekerDeviceAvailability.car(client);
    }

    private SeekerConsoleRules.Availability cameraAvailability() {
        return SeekerDeviceAvailability.camera(client);
    }

    private SeekerConsoleRules.Availability recallAvailability() {
        return SeekerDeviceAvailability.recall(client);
    }

    private boolean networkVisible() {
        ClientPlayerEntity player = client == null ? null : client.player;
        return player != null && SeekerConsoleRules.networkVisible(
                TabletItemLookup.isTablet(player.getStackInHand(hand)));
    }

    private boolean hotbarHintVisible() {
        ClientPlayerEntity player = client == null ? null : client.player;
        return player != null && SeekerConsoleRules.hotbarHintVisible(
                TabletItemLookup.isTablet(player.getStackInHand(hand)), hand == Hand.OFF_HAND);
    }

    private int statusRowCount() {
        return 3 + (SeekerConsoleRules.batteryVisible(SeekerClientState.carState()) ? 1 : 0);
    }

    private int currentLayoutKey() {
        return (confirmingRecall ? 1 : 0) | (networkVisible() ? 2 : 0) | (hotbarHintVisible() ? 4 : 0)
                | (statusRowCount() << 3);
    }

    private List<StatusRow> statusRows(ClientPlayerEntity player) {
        List<StatusRow> rows = new ArrayList<>(4);
        SeekerCarState carState = SeekerClientState.carState();
        int cooldown = SeekerCooldowns.remainingTicks(player);
        SeekerDeviceEntity car = SeekerDeviceAvailability.resolve(client, SeekerClientState.carEntityId(),
                SeekerCarEntity.class);
        Text carValue = switch (SeekerConsoleRules.carStatus(carState, cooldown)) {
            case NONE -> Text.translatable("screen.sparkdlc.seeker_console.car.none");
            case READY -> Text.translatable("screen.sparkdlc.seeker_console.car.ready");
            case COOLDOWN -> Text.translatable("screen.sparkdlc.seeker_console.car.cooldown",
                    SeekerConsoleRules.secondsCeil(cooldown),
                    Text.translatable(SeekerClientState.cooldownReason().translationKey()));
            case DEPLOYED -> withDistance("screen.sparkdlc.seeker_console.car.deployed",
                    "screen.sparkdlc.seeker_console.car.deployed.unknown_distance",
                    SeekerDeviceAvailability.horizontalDistanceSquared(player, car));
            case SWALLOWED -> Text.translatable("screen.sparkdlc.seeker_console.car.swallowed");
        };
        rows.add(new StatusRow(labelled("screen.sparkdlc.seeker_console.car", carValue), TEXT_COLOR));
        if (SeekerConsoleRules.batteryVisible(carState)) {
            int battery = SeekerClientState.carBattery();
            int color = SeekerRules.isBatteryCritical(battery) ? CRITICAL_COLOR
                    : SeekerRules.isBatteryWarning(battery) ? WARNING_COLOR : TEXT_COLOR;
            rows.add(new StatusRow(Text.translatable("screen.sparkdlc.seeker_console.battery", battery), color));
        }
        SeekerDeviceAvailability.CameraSummary cameras = SeekerDeviceAvailability.cameraSummary(client);
        Text cameraValue = cameras.count() > 0
                ? withDistance("screen.sparkdlc.seeker_console.camera.placed",
                        "screen.sparkdlc.seeker_console.camera.placed.unknown_distance",
                        cameras.nearestHorizontalDistanceSquared(), cameras.count())
                : Text.translatable("screen.sparkdlc.seeker_console.camera.none");
        rows.add(new StatusRow(labelled("screen.sparkdlc.seeker_console.camera", cameraValue), TEXT_COLOR));
        int markTicks = SeekerClientState.markRemainingTicks();
        rows.add(SeekerClientState.markTarget() != null && markTicks > 0
                ? new StatusRow(Text.translatable("screen.sparkdlc.seeker_console.mark",
                        SeekerConsoleRules.secondsCeil(markTicks)), CRITICAL_COLOR)
                : new StatusRow(Text.translatable("screen.sparkdlc.seeker_console.mark.none"), HINT_COLOR));
        return rows;
    }

    private OrderedText fit(Text text, int maxWidth) {
        return Language.getInstance().reorder(textRenderer.trimToWidth(text, maxWidth));
    }

    private static Text labelled(String labelKey, Text value) {
        return Text.translatable(labelKey).append(": ").append(value);
    }

    /**
     * {@code key} with the leading arguments plus the whole metres of a horizontal distance squared as its last
     * argument; when the distance is unknown (the device is not tracked by this client) {@code unknownKey} with the
     * leading arguments only, so a far device never shows a made-up number.
     * 在前置参数之后把水平距离平方换算的整米数作为最后一个参数传给 {@code key}；距离未知时（本客户端未追踪该设备）
     * 改用只带前置参数的 {@code unknownKey}，远处设备从不显示臆测的数字。
     */
    private static Text withDistance(String key, String unknownKey, double horizontalDistanceSquared,
                                     Object... leading) {
        if (horizontalDistanceSquared < 0.0) {
            return Text.translatable(unknownKey, leading);
        }
        Object[] arguments = Arrays.copyOf(leading, leading.length + 1);
        arguments[leading.length] = Long.toString(Math.round(Math.sqrt(horizontalDistanceSquared)));
        return Text.translatable(key, arguments);
    }

    private record StatusRow(Text text, int color) {
    }
}
