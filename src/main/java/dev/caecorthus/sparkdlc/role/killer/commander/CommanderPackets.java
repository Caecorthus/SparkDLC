package dev.caecorthus.sparkdlc.role.killer.commander;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Uuids;

import java.util.List;
import java.util.UUID;

/**
 * The Commander's payloads. C2S {@link Request} (ability key) asks for the threat menu and {@link Select} answers it
 * with the menu's token; the server re-checks role, liveness, cooldown, locks and the target on both. S2C {@link Menu}
 * lists the markable players; {@link Status} tells every living effective killer the current threats and tells the
 * Commander whether the last-killer kit is unlocked (empty for everyone else).
 * 指挥官的数据包。C2S {@link Request}（技能键）请求威胁菜单，{@link Select} 携带菜单令牌作答；服务端对两者都重新检查职业、
 * 存活、冷却、限制与目标。S2C {@link Menu} 列出可标记的玩家；{@link Status} 告知每名存活的有效杀手当前威胁，并告知指挥官
 * 最后杀手套装是否已解锁（对其他人为空）。
 */
public final class CommanderPackets {
    private CommanderPackets() {}

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Request.ID, Request.CODEC);
        PayloadTypeRegistry.playC2S().register(Select.ID, Select.CODEC);
        PayloadTypeRegistry.playS2C().register(Menu.ID, Menu.CODEC);
        PayloadTypeRegistry.playS2C().register(Status.ID, Status.CODEC);
        PayloadTypeRegistry.playS2C().register(Cooldown.ID, Cooldown.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.ID,
                (packet, context) -> context.server().execute(() -> CommanderRole.requestMenu(context.player())));
        ServerPlayNetworking.registerGlobalReceiver(Select.ID,
                (packet, context) -> context.server().execute(() ->
                        CommanderRole.select(context.player(), packet.target(), packet.token())));
    }

    public record Request() implements CustomPayload {
        public static final Id<Request> ID = new Id<>(SparkDLC.id("request_commander_menu"));
        public static final PacketCodec<RegistryByteBuf, Request> CODEC = PacketCodec.unit(new Request());
        @Override public Id<Request> getId() { return ID; }
    }

    public record Select(UUID target, int token) implements CustomPayload {
        public static final Id<Select> ID = new Id<>(SparkDLC.id("select_commander_threat"));
        public static final PacketCodec<RegistryByteBuf, Select> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC, Select::target, PacketCodecs.VAR_INT, Select::token, Select::new);
        @Override public Id<Select> getId() { return ID; }
    }

    public record Menu(int token, List<UUID> targets, List<String> names) implements CustomPayload {
        public static final Id<Menu> ID = new Id<>(SparkDLC.id("open_commander_menu"));
        public static final PacketCodec<RegistryByteBuf, Menu> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, Menu::token, Uuids.PACKET_CODEC.collect(PacketCodecs.toList()), Menu::targets,
                PacketCodecs.STRING.collect(PacketCodecs.toList()), Menu::names, Menu::new);
        @Override public Id<Menu> getId() { return ID; }
    }

    public record Cooldown(int seconds) implements CustomPayload {
        public static final Id<Cooldown> ID = new Id<>(SparkDLC.id("commander_cooldown"));
        public static final PacketCodec<RegistryByteBuf, Cooldown> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, Cooldown::seconds, Cooldown::new);
        @Override public Id<Cooldown> getId() { return ID; }
    }

    public record Status(boolean lastKiller, List<UUID> threats) implements CustomPayload {
        public static final Id<Status> ID = new Id<>(SparkDLC.id("commander_status"));
        public static final Status EMPTY = new Status(false, List.of());
        public static final PacketCodec<RegistryByteBuf, Status> CODEC = PacketCodec.tuple(
                PacketCodecs.BOOL, Status::lastKiller, Uuids.PACKET_CODEC.collect(PacketCodecs.toList()),
                Status::threats, Status::new);
        @Override public Id<Status> getId() { return ID; }
    }
}
