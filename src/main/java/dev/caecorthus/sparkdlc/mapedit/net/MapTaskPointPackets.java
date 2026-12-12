package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** Editor requests bind both the logical map and its physical copy. */
public final class MapTaskPointPackets {
    public static final int QUERY=0, LOCATE=1, ADD=2, REMOVE=3;
    private MapTaskPointPackets() { }
    public record Point(String kind, BlockPos pos, int stamp) { }
    public record Action(Identifier map, Identifier world, long request, int action, BlockPos pos, String kind, int stamp, boolean confirmed) implements CustomPayload {
        public static final Id<Action> ID=new Id<>(SparkDLC.id("map_task_points"));
        public static final PacketCodec<RegistryByteBuf,Action> CODEC=PacketCodec.of(Action::write,Action::read);
        public Action {
            if(map==null || world==null || request<=0 || action<QUERY || action>REMOVE || kind==null || kind.length()>64)throw new IllegalArgumentException("Invalid task point action");
            pos=pos.toImmutable();
        }
        public Id<? extends CustomPayload> getId(){return ID;}
        private void write(PacketByteBuf b){b.writeIdentifier(map);b.writeIdentifier(world);b.writeVarLong(request);b.writeVarInt(action);b.writeBlockPos(pos);b.writeString(kind,64);b.writeInt(stamp);b.writeBoolean(confirmed);}
        private static Action read(PacketByteBuf b){return new Action(b.readIdentifier(),b.readIdentifier(),b.readVarLong(),b.readVarInt(),b.readBlockPos(),b.readString(64),b.readInt(),b.readBoolean());}
    }
    public record State(Identifier map, Identifier world, long request, NbtCompound info) implements CustomPayload {
        public static final Id<State> ID=new Id<>(SparkDLC.id("map_task_point_state"));
        public static final PacketCodec<RegistryByteBuf,State> CODEC=PacketCodec.of(State::write,State::read);
        public State {info=info.copy();}
        public Id<? extends CustomPayload> getId(){return ID;}
        private void write(PacketByteBuf b){b.writeIdentifier(map);b.writeIdentifier(world);b.writeVarLong(request);b.writeNbt(info);}
        private static State read(PacketByteBuf b){
            var map=b.readIdentifier();var world=b.readIdentifier();long request=b.readVarLong();
            if(!(b.readNbt(NbtSizeTracker.of(256*1024L)) instanceof NbtCompound info))throw new IllegalArgumentException("Missing task point state");
            if(request<=0 || info.getList("points",10).size()>256)throw new IllegalArgumentException("Oversized task point state");
            return new State(map,world,request,info);
        }
    }
}
