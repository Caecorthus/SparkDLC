package dev.caecorthus.sparkdlc.role.civilian.xiake;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;

import java.util.UUID;

public final class XiaKePackets {
    private XiaKePackets() {}

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Request.ID, PacketCodec.unit(new Request()));
        PayloadTypeRegistry.playC2S().register(Submit.ID, Submit.CODEC);
        PayloadTypeRegistry.playS2C().register(Menu.ID, Menu.CODEC);
        PayloadTypeRegistry.playS2C().register(GunFired.ID, PacketCodec.unit(new GunFired()));
        ServerPlayNetworking.registerGlobalReceiver(Request.ID, (packet, context) -> XiaKeInquest.request(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(Submit.ID, (packet, context) -> XiaKeInquest.submit(context.player(), packet));
    }

    public record GunFired() implements CustomPayload {
        public static final Id<GunFired> ID = new Id<>(SparkDLC.id("xia_ke_gun_fired"));
        @Override public Id<GunFired> getId() { return ID; }
    }

    public record Request() implements CustomPayload {
        public static final Id<Request> ID = new Id<>(SparkDLC.id("xia_ke_inquest"));
        @Override public Id<Request> getId() { return ID; }
    }

    public record Submit(UUID token, Identifier cause, UUID killer, Identifier role) implements CustomPayload {
        public static final Id<Submit> ID = new Id<>(SparkDLC.id("xia_ke_verdict"));
        static final PacketCodec<RegistryByteBuf, Submit> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC, Submit::token, Identifier.PACKET_CODEC, Submit::cause,
                Uuids.PACKET_CODEC, Submit::killer, Identifier.PACKET_CODEC, Submit::role, Submit::new);
        @Override public Id<Submit> getId() { return ID; }
    }

    public record Menu(UUID token, NbtCompound choices) implements CustomPayload {
        public static final Id<Menu> ID = new Id<>(SparkDLC.id("xia_ke_inquest_menu"));
        static final PacketCodec<RegistryByteBuf, Menu> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC, Menu::token, PacketCodecs.NBT_COMPOUND, Menu::choices, Menu::new);
        @Override public Id<Menu> getId() { return ID; }
    }
}
