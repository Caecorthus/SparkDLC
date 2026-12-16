package dev.caecorthus.sparkdlc.client.role.civilian.seeker.console;

import dev.caecorthus.sparkdlc.client.role.civilian.seeker.SeekerClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.seeker.console.SeekerConsolePaint.Key;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerCarState;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerSessionMode;
import dev.caecorthus.sparkdlc.role.civilian.seeker.console.SeekerConsoleDevices;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCarEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCooldowns;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.net.SeekerCarRecallC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.seeker.net.SeekerRemoteOpenC2SPacket;
import dev.caecorthus.sparkdlc.tablet.TabletItemLookup;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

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
    private final Hand hand;
    private boolean confirmingRecall;
    private boolean sent;
    private SeekerConsoleLayout layout;
    /** Layout-affecting state captured at the last init. / 上次 init 时记录的影响布局的状态。 */
    private int layoutKey;
    private List<OrderedText> notice = List.of();
    @Nullable
    private ConsoleButton driveButton;
    @Nullable
    private ConsoleButton cameraButton;
    @Nullable
    private ConsoleButton recallButton;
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
        layout = SeekerConsoleLayout.centered(width, height, 0);
        if (confirmingRecall) {
            notice = textRenderer.wrapLines(Text.translatable("screen.sparkdlc.seeker_console.recall_confirm"),
                    layout.innerWidth() - 32);
            // Keep Confirm away from the Recall click. / 确认键与回收键错位，避免双击误回收。
            confirmButton = key(Key.CONFIRM, layout.right(), layout.footerY(), layout.bayWidth(),
                    button -> confirmRecall());
            key(Key.CANCEL, layout.left(), layout.footerY(), layout.bayWidth(), button -> setConfirming(false));
        } else {
            notice = hotbarHintVisible()
                    ? textRenderer.wrapLines(Text.translatable("screen.sparkdlc.seeker_console.hint.hotbar"),
                            layout.innerWidth())
                    : List.of();
            layout = SeekerConsoleLayout.centered(width, height, Math.min(2, notice.size()));
            driveButton = key(Key.DRIVE, layout.left(), layout.primaryY(), layout.bayWidth(),
                    button -> openRemote(SeekerSessionMode.CAR));
            cameraButton = key(Key.VIEW, layout.right(), layout.primaryY(), layout.bayWidth(),
                    button -> openRemote(SeekerSessionMode.CAMERA));
            boolean tablet = networkVisible();
            int keyWidth = layout.footerWidth(tablet);
            recallButton = key(Key.RECALL, layout.left(), layout.footerY(), keyWidth, button -> setConfirming(true));
            if (tablet) {
                networkButton = key(Key.TABLET, layout.tabletX(), layout.footerY(), keyWidth,
                        button -> openPoliceNetwork());
            }
            int closeX = layout.left() + layout.innerWidth() - keyWidth;
            key(Key.CLOSE, closeX, layout.footerY(), keyWidth, button -> close());
        }
        refreshButtons();
    }

    private ConsoleButton key(Key key, int x, int y, int width, ButtonWidget.PressAction action) {
        return addDrawableChild(new ConsoleButton(key, x, y, width, action));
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
        ClientPlayerEntity player = client == null ? null : client.player;
        int ticks = SeekerClientState.markRemainingTicks();
        boolean marked = player != null && SeekerClientState.markTarget() != null && ticks > 0;
        Text mark = marked ? Text.translatable("screen.sparkdlc.seeker_console.mark",
                SeekerConsoleRules.secondsCeil(ticks)) : Text.translatable("screen.sparkdlc.seeker_console.mark.none");
        SeekerConsolePaint.panel(context, textRenderer, layout, title, mark, marked);
        if (player == null) {
            return;
        }
        SeekerCarState car = SeekerClientState.carState();
        int cooldown = SeekerCooldowns.remainingTicks(player);
        SeekerConsoleRules.CarStatus status = SeekerConsoleRules.carStatus(car, cooldown);
        SeekerConsolePaint.car(context, textRenderer, layout, status, carValue(player, status, cooldown),
                SeekerConsoleRules.batteryVisible(car) ? SeekerClientState.carBattery() : -1);
        SeekerDeviceAvailability.CameraSummary cameras = SeekerDeviceAvailability.cameraSummary(client);
        Text value = cameras.count() > 0
                ? withDistance("screen.sparkdlc.seeker_console.camera.placed",
                        "screen.sparkdlc.seeker_console.camera.placed.unknown_distance",
                        cameras.nearestHorizontalDistanceSquared(), cameras.count())
                : Text.translatable("screen.sparkdlc.seeker_console.camera.none");
        SeekerConsolePaint.camera(context, textRenderer, layout, value, cameras.count() > 0);
        SeekerConsolePaint.notice(context, textRenderer, layout, notice, confirmingRecall);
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
            applyAvailability(driveButton, carAvailability());
        }
        if (cameraButton != null) {
            applyAvailability(cameraButton, cameraAvailability());
        }
        if (recallButton != null) {
            applyAvailability(recallButton, recallAvailability());
        }
        if (confirmButton != null) {
            confirmButton.active = !sent && recallAvailability() == SeekerConsoleRules.Availability.AVAILABLE;
        }
        if (networkButton != null) {
            networkButton.active = networkVisible();
        }
    }

    private void applyAvailability(ConsoleButton button, SeekerConsoleRules.Availability availability) {
        button.active = !sent && availability == SeekerConsoleRules.Availability.AVAILABLE;
        MutableText label = button.key.label();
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

    private int currentLayoutKey() {
        return (confirmingRecall ? 1 : 0) | (networkVisible() ? 2 : 0) | (hotbarHintVisible() ? 4 : 0)
                | (SeekerConsoleRules.batteryVisible(SeekerClientState.carState()) ? 8 : 0);
    }

    private Text carValue(ClientPlayerEntity player, SeekerConsoleRules.CarStatus status, int cooldown) {
        SeekerDeviceEntity car = SeekerDeviceAvailability.resolve(client, SeekerClientState.carEntityId(),
                SeekerCarEntity.class);
        return switch (status) {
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

    /** Vanilla owns focus, narration and activation. / 焦点、旁白和激活仍交给原版。 */
    private final class ConsoleButton extends ButtonWidget {
        private final Key key;
        private long pressedUntil;

        ConsoleButton(Key key, int x, int y, int width, PressAction action) {
            super(x, y, width, SeekerConsoleLayout.KEY_HEIGHT, key.label(), action, DEFAULT_NARRATION_SUPPLIER);
            this.key = key;
        }

        @Override
        public void onPress() {
            pressedUntil = Util.getMeasuringTimeMs() + 100L;
            super.onPress();
        }

        @Override
        protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            SeekerConsolePaint.button(context, textRenderer, this, key, Util.getMeasuringTimeMs() < pressedUntil);
        }
    }
}
