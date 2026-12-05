package dev.caecorthus.sparkdlc.mapintro;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.Objects;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** The public map briefing, captured once by the server at round start. / 服务端在开局固定下来的公开地图简报。 */
public record MapIntroPayload(Identifier world, long round, String title, String description, int players,
                              boolean jumpAllowed) implements CustomPayload {
    public static final int MAX_TITLE_LENGTH = 256;
    public static final int MAX_DESCRIPTION_LENGTH = 4096;
    public static final Id<MapIntroPayload> ID = new Id<>(SparkDLC.id("map_intro"));
    public static final PacketCodec<RegistryByteBuf, MapIntroPayload> CODEC =
            PacketCodec.of(MapIntroPayload::write, MapIntroPayload::read);

    public MapIntroPayload {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(description, "description");
        if (round < 1 || players < 0 || title.length() > MAX_TITLE_LENGTH
                || description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("Invalid map briefing");
        }
    }

    private void write(PacketByteBuf buffer) {
        buffer.writeIdentifier(world);
        buffer.writeVarLong(round);
        buffer.writeString(title, MAX_TITLE_LENGTH);
        buffer.writeString(description, MAX_DESCRIPTION_LENGTH);
        buffer.writeVarInt(players);
        buffer.writeBoolean(jumpAllowed);
    }

    private static MapIntroPayload read(PacketByteBuf buffer) {
        return new MapIntroPayload(buffer.readIdentifier(), buffer.readVarLong(),
                buffer.readString(MAX_TITLE_LENGTH), buffer.readString(MAX_DESCRIPTION_LENGTH),
                buffer.readVarInt(), buffer.readBoolean());
    }

    @Override
    public Id<MapIntroPayload> getId() {
        return ID;
    }
}
