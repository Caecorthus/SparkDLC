package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** File operations use a server-issued token, never a client-selected filesystem path. */
public record MapImportRequestC2SPacket(Identifier outputMap,String token,int action,long requestId) implements CustomPayload {
    public static final int IMPORT=0,RETRY=1,RECHECK=2;
    public static final Id<MapImportRequestC2SPacket> ID=new Id<>(SparkDLC.id("map_import_request"));
    public static final PacketCodec<RegistryByteBuf,MapImportRequestC2SPacket> CODEC=PacketCodec.tuple(
            Identifier.PACKET_CODEC,MapImportRequestC2SPacket::outputMap,
            PacketCodecs.string(96),MapImportRequestC2SPacket::token,
            PacketCodecs.VAR_INT,MapImportRequestC2SPacket::action,
            PacketCodecs.VAR_LONG,MapImportRequestC2SPacket::requestId,MapImportRequestC2SPacket::new);
    public MapImportRequestC2SPacket {
        if(outputMap==null||outputMap.toString().length()>256||token==null||token.length()>96||action<IMPORT||action>RECHECK||requestId<=0)throw new IllegalArgumentException("Invalid map import request");
        if(action!=RECHECK&&!token.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid inbox token");
        if(action==RECHECK&&!token.isEmpty())throw new IllegalArgumentException("A map recheck has no source file token");
    }
    @Override public Id<? extends CustomPayload> getId(){return ID;}
}
