package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;

/**
 * Feeds {@link SelfSelectTalkers} from Simple Voice Chat's client events. Reached only through
 * {@code client.voice.IncomingVoiceEffects}, the client side of {@code voice.ClientVoiceReceivers}, so the class and
 * the Simple Voice Chat types it names load only when that mod is installed.
 * <p>
 * The opening's voice reaches a listener as a static sound packet the server builds from the speaker's microphone
 * packet ({@code SparkDlcVoiceChatPlugin.relaySelfSelectSpeaker}): Simple Voice Chat 2.6 gives such a packet the
 * speaker's UUID as its channel id, which is the id of the client event, one event per 20 ms frame and one with an
 * empty frame when the speaker stops. If the relay ever set a channel id of its own, this would stop naming the
 * speaker. The own microphone is the client sound event, one per frame actually transmitted (push-to-talk held or
 * voice activation open; Simple Voice Chat reads the key's raw state, so it works with a screen open). Both are
 * lowest-priority observers that never change the audio.
 * <p>
 * 用 Simple Voice Chat 的客户端事件为 {@link SelfSelectTalkers} 提供数据。只经由 {@code client.voice.IncomingVoiceEffects}
 * （{@code voice.ClientVoiceReceivers} 的客户端一侧）接入，因此本类及其引用的 Simple Voice Chat 类型只在安装了该模组时才会加载。
 * 开局阶段的语音以静态语音包到达听者，由服务端根据说话者的麦克风包构造（{@code SparkDlcVoiceChatPlugin.relaySelfSelectSpeaker}）：
 * Simple Voice Chat 2.6 以说话者的 UUID 作为这种包的频道 id，也就是客户端事件的 id；每 20 毫秒一帧各触发一次，说话者停止时再触发
 * 一次空帧。如果转发将来自行设置频道 id，这里就不再能认出说话者。自己的麦克风对应客户端发声事件，每实际发送一帧触发一次（按住
 * 按键说话，或语音激活开启；Simple Voice Chat 读取按键的原始状态，因此打开界面时同样有效）。两者都是最低优先级的观察者，从不改动
 * 音频。
 */
public final class SelfSelectTalkReceiver {
    private SelfSelectTalkReceiver() {
    }

    public static void register(EventRegistration registration) {
        registration.registerEvent(ClientReceiveSoundEvent.StaticSound.class, SelfSelectTalkReceiver::heard,
                Integer.MIN_VALUE);
        registration.registerEvent(ClientSoundEvent.class, SelfSelectTalkReceiver::spoke, Integer.MIN_VALUE);
        // A voice chat that reconnects starts from silence. / 语音重新连接后从无人说话开始。
        registration.registerEvent(ClientVoicechatConnectionEvent.class, event -> SelfSelectClient.talkers().silence());
    }

    private static void heard(ClientReceiveSoundEvent.StaticSound event) {
        short[] frame = event.getRawAudio();
        // The empty frame is the end of a transmission, not speech. / 空帧表示一次发言结束，不是语音。
        if (event.isCancelled() || frame == null || frame.length == 0) {
            return;
        }
        SelfSelectClient.talkers().heard(event.getId(), SelfSelectTalkers.now());
    }

    private static void spoke(ClientSoundEvent event) {
        short[] frame = event.getRawAudio();
        if (event.isCancelled() || frame == null || frame.length == 0) {
            return;
        }
        SelfSelectClient.talkers().speaking(SelfSelectTalkers.now());
    }
}
