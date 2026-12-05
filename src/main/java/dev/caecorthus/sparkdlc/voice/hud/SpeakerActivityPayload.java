package dev.caecorthus.sparkdlc.voice.hud;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * S2C, sent to one listener: the apparent identities of the voice channels that actually passed the existing voice
 * routing filters for that listener. {@code speaker} is the entity Simple Voice Chat already names in its own packets;
 * {@code appearance} is the identity to show (a disguise when one is active). At most {@link #MAX_ENTRIES} rows.
 * 服务端发往单个听者：对该听者真正通过现有语音路由过滤的语音频道及其表面身份。{@code speaker} 是 Simple Voice Chat
 * 自己的包里本就带有的实体；{@code appearance} 是要显示的身份（伪装生效时为伪装对象）。最多 {@link #MAX_ENTRIES} 行。
 */
public record SpeakerActivityPayload(Identifier world, List<Entry> entries) implements CustomPayload {
    public static final byte PROXIMITY = 0, RADIO = 1, GROUP = 2;
    public static final int MAX_ENTRIES = 64;
    public static final Id<SpeakerActivityPayload> ID = new Id<>(SparkDLC.id("voice_speaker_activity"));
    public static final PacketCodec<RegistryByteBuf, SpeakerActivityPayload> CODEC =
            PacketCodec.of(SpeakerActivityPayload::write, SpeakerActivityPayload::read);

    public SpeakerActivityPayload {
        Objects.requireNonNull(world, "world");
        entries = List.copyOf(entries);
        if (entries.size() > MAX_ENTRIES) throw new IllegalArgumentException("Too many voice channels");
    }

    public record Entry(UUID channel, UUID speaker, UUID appearance, byte kind, float distance) {
        public Entry {
            Objects.requireNonNull(channel, "channel");
            Objects.requireNonNull(speaker, "speaker");
            Objects.requireNonNull(appearance, "appearance");
            if (speaker.equals(new UUID(0, 0)) || appearance.equals(new UUID(0, 0)) || kind < PROXIMITY || kind > GROUP
                    || !Float.isFinite(distance) || distance < 0) {
                throw new IllegalArgumentException("Invalid speaking-player entry");
            }
        }
    }

    private void write(RegistryByteBuf buffer) {
        buffer.writeIdentifier(world);
        buffer.writeVarInt(entries.size());
        for (Entry entry : entries) {
            buffer.writeUuid(entry.channel());
            buffer.writeUuid(entry.speaker());
            buffer.writeUuid(entry.appearance());
            buffer.writeByte(entry.kind());
            buffer.writeFloat(entry.distance());
        }
    }

    private static SpeakerActivityPayload read(RegistryByteBuf buffer) {
        Identifier world = buffer.readIdentifier();
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) throw new IllegalArgumentException("Invalid voice channel count");
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry(buffer.readUuid(), buffer.readUuid(), buffer.readUuid(), buffer.readByte(), buffer.readFloat()));
        }
        return new SpeakerActivityPayload(world, entries);
    }

    @Override
    public Id<SpeakerActivityPayload> getId() {
        return ID;
    }
}
