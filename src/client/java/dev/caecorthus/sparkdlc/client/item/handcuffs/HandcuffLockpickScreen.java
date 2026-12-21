package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockRules;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickC2SPacket;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import static dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket.CLOCK;
import static dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket.CLOSED;
import static dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket.FAILED;
import static dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket.PLAYING;
import static dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket.SOLVED;

/**
 * One attempt. The wearer clicks the last rendered tick and only the server advances pins or counts strikes.
 * 一次开锁尝试。佩戴者点击的是上一帧显示的刻数，只有服务端能推进弹子或累计失误。
 */
final class HandcuffLockpickScreen extends Screen {
    static final String KEY = "gui.sparkdlc.handcuffs.lockpick.";

    private final HandcuffLockpickAnimation animation;
    private HandcuffLockpickS2CPacket state;
    private int pinsSet;
    private int shownTick;
    private boolean pending;
    private boolean spaceDown;
    private boolean abandoned;

    HandcuffLockpickScreen(HandcuffLockpickS2CPacket state) {
        super(Text.translatable(KEY + "title"));
        this.state = state;
        pinsSet = state.pin();
        shownTick = state.elapsed();
        animation = new HandcuffLockpickAnimation(shownTick);
    }

    int session() {
        return state.session();
    }

    void accept(HandcuffLockpickS2CPacket packet) {
        // The clock only: the pick, the last reaction and a click on its way stay as they are.
        // 仅时钟：拨片、上一次反馈与正在途中的点击保持不变。
        if (packet.status() == CLOCK) {
            animation.resync(packet.elapsed());
            return;
        }
        // An answer that judged no click (a second click in one server tick) frees the next click silently.
        // 未裁决任何点击的答复（同一服务端刻里的第二次点击）无声地放开下一次点击。
        boolean judged = packet.status() != PLAYING || packet.pin() != state.pin()
                || packet.strikes() != state.strikes();
        state = packet;
        pending = false;
        if (!judged) {
            animation.resync(state.elapsed());
            return;
        }
        if (state.status() == CLOSED) {
            close();
            return;
        }
        // Only PLAYING carries a current pin. Keep the last progress on failure.
        // 只有进行中的包带有当前弹子，失败时保留上次进度。
        if (state.status() == PLAYING) {
            pinsSet = state.pin();
        } else if (state.status() == SOLVED) {
            pinsSet = HandcuffLockRules.PINS;
        }
        animation.sync(state.elapsed());
        playFeedback();
    }

    private void playFeedback() {
        if (client == null) {
            return;
        }
        PositionedSoundInstance sound = switch (state.status()) {
            case SOLVED -> PositionedSoundInstance.master(SoundEvents.BLOCK_CHAIN_BREAK, 1.1F, 0.8F);
            case FAILED -> PositionedSoundInstance.master(SoundEvents.BLOCK_IRON_DOOR_CLOSE, 0.85F, 0.55F);
            default -> state.lastPickSet()
                    ? PositionedSoundInstance.master(SoundEvents.BLOCK_CHAIN_PLACE, 1.2F + pinsSet * 0.1F, 0.65F)
                    : PositionedSoundInstance.master(SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, 1.2F, 0.4F);
        };
        client.getSoundManager().play(sound);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void tick() {
        animation.tick();
        if (state.status() != PLAYING && animation.resultOver()) {
            close();
        }
    }

    /** Replacement also gives up the attempt. A server end never echoes a close. / 被替换也算放弃，服务端结束时不回发关闭包。 */
    @Override
    public void removed() {
        if (!abandoned && state.status() == PLAYING) {
            abandoned = true;
            if (ClientPlayNetworking.canSend(HandcuffLockpickC2SPacket.ID)) {
                ClientPlayNetworking.send(HandcuffLockpickC2SPacket.close(session()));
            }
        }
        super.removed();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && HandcuffLockpickLayout.of(width, height).contains(x, y)) {
            pick();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (client != null && client.options.inventoryKey.matchesKey(key, scan)) {
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE) {
            if (!spaceDown) {
                spaceDown = true;
                pick();
            }
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            spaceDown = false;
            return true;
        }
        return super.keyReleased(key, scan, modifiers);
    }

    private void pick() {
        if (state.status() == PLAYING && !pending && ClientPlayNetworking.canSend(HandcuffLockpickC2SPacket.ID)) {
            pending = true;
            ClientPlayNetworking.send(HandcuffLockpickC2SPacket.pick(session(), shownTick));
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Screen.render receives frame duration in 1.21.1. Read the partial tick separately.
        // 1.21.1 传入的是帧时长，另取当前刻的小数部分。
        float partial = client.getRenderTickCounter().getTickDelta(false);
        float time = animation.time(partial);
        shownTick = (int) time;
        HandcuffLockpickLayout layout = HandcuffLockpickLayout.of(width, height);
        context.fill(0, 0, width, height, 0x80050A10);
        context.getMatrices().push();
        context.getMatrices().translate(layout.left(), layout.top(), 0);
        HandcuffLockpickPaint.draw(context, textRenderer, title, state, pinsSet, time, animation.reaction(partial));
        context.getMatrices().pop();
    }
}
