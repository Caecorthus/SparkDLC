package dev.caecorthus.sparkdlc.voice.hud;

import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.SoundPacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.packets.EntitySoundPacket;
import de.maxhenkel.voicechat.api.packets.LocationalSoundPacket;
import de.maxhenkel.voicechat.api.packets.SoundPacket;
import java.util.UUID;
import net.minecraft.util.math.Vec3d;

/**
 * Observes final per-recipient routing at the lowest priority, after every rule that may cancel a packet, without
 * cancelling, duplicating or changing any audio. Loaded only with Simple Voice Chat.
 * 以最低优先级观察最终的逐接收者路由（在所有可能取消语音包的规则之后），不取消、不复制、不改变任何音频。仅在安装
 * Simple Voice Chat 时加载。
 */
public final class SpeakerVoiceObserver {
    private SpeakerVoiceObserver() { }

    public static void register(EventRegistration registration) {
        registration.registerEvent(EntitySoundPacketEvent.class, SpeakerVoiceObserver::observe, Integer.MIN_VALUE);
        registration.registerEvent(LocationalSoundPacketEvent.class, SpeakerVoiceObserver::observe, Integer.MIN_VALUE);
        registration.registerEvent(StaticSoundPacketEvent.class, SpeakerVoiceObserver::observe, Integer.MIN_VALUE);
    }

    public static void observe(SoundPacketEvent<?> event) {
        if (event.isCancelled() || event.getReceiverConnection() == null || event.getReceiverConnection().getPlayer() == null
                || !(event.getPacket() instanceof SoundPacket packet)) return;
        byte[] data = packet.getOpusEncodedData();
        if (data == null || data.length == 0) return;
        UUID speaker = packet.getSender();
        byte kind = SpeakerActivityPayload.GROUP;
        float distance = 0;
        Vec3d position = null;
        if (packet instanceof EntitySoundPacket entity) {
            speaker = entity.getEntityUuid();
            kind = SpeakerActivityPayload.PROXIMITY;
            distance = entity.getDistance();
        } else if (packet instanceof LocationalSoundPacket located) {
            if (located.getPosition() == null) return;
            kind = SpeakerActivityPayload.RADIO;
            distance = located.getDistance();
            position = new Vec3d(located.getPosition().getX(), located.getPosition().getY(), located.getPosition().getZ());
        }
        SpeakerActivityService.observe(event.getReceiverConnection().getPlayer().getUuid(), packet.getChannelId(), speaker,
                kind, distance, position, System.nanoTime() / 1_000_000);
    }
}
