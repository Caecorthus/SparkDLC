package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.doctor4t.wathe.api.Role;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Game tests of other features (the map workflow's round-flow suite) read the running opening, which is
 * package-private state of the server, through this class of the same runtime package.
 * 其他功能的游戏测试（地图流程的对局流程套件）通过这个处于同一运行时包中的类读取进行中的开局阶段，后者是服务端的包内状态。
 */
public final class SelfSelectFlowAccess {
    private SelfSelectFlowAccess() {
    }

    /** The running opening as an opaque identity, null when none runs. / 进行中的开局阶段（仅作身份比较），没有时为 null。 */
    public static @Nullable Object opening(MinecraftServer server) {
        return SelfSelectService.current(server);
    }

    /**
     * The server tick of the last start attempt that reached the opening; the abandonment rule drops an opening
     * whose last attempt is more than one tick old. -1 when no opening runs.
     * 最近一次到达开局阶段的开局尝试所在的服务器刻；放弃规则会丢弃最近一次尝试已超过一刻的开局阶段。没有开局阶段时为 -1。
     */
    public static int lastHoldTick(MinecraftServer server) {
        SelfSelectOpening opening = SelfSelectService.current(server);
        return opening == null ? -1 : opening.lastHoldTick;
    }

    /** Whether the running opening is the one of this world. / 进行中的开局阶段是否属于该世界。 */
    public static boolean runsIn(MinecraftServer server, net.minecraft.server.world.ServerWorld world) {
        SelfSelectOpening opening = SelfSelectService.current(server);
        return opening != null && opening.worldKey.equals(world.getRegistryKey());
    }

    /** Every picker among {@code players} picks the first offered role, as a client would; returns how many did. / {@code players} 中的每名自选者像客户端那样选择第一个可选身份；返回人数。 */
    public static int pickFirstOption(MinecraftServer server, Collection<ServerPlayerEntity> players) {
        SelfSelectOpening opening = SelfSelectService.current(server);
        int picked = 0;
        if (opening != null) {
            for (ServerPlayerEntity player : players) {
                if (opening.picks(player.getUuid())) {
                    SelfSelectService.choose(player, 0);
                    picked++;
                }
            }
        }
        return picked;
    }

    /** The role each participant will start the round as; a picker's is known once the draw is done. / 每名参与者开局时的身份；自选者的要到抽签完成后才确定。 */
    public static Map<UUID, Role> startRoles(MinecraftServer server) {
        Map<UUID, Role> roles = new LinkedHashMap<>();
        SelfSelectOpening opening = SelfSelectService.current(server);
        if (opening != null) {
            for (UUID player : opening.seats.keySet()) {
                Role role = opening.startRole(player);
                if (role != null) {
                    roles.put(player, role);
                }
            }
        }
        return roles;
    }

    /** The traits planned for each participant. / 为每名参与者规划的词条。 */
    public static Map<UUID, List<Identifier>> plannedTraits(MinecraftServer server) {
        Map<UUID, List<Identifier>> traits = new LinkedHashMap<>();
        SelfSelectOpening opening = SelfSelectService.current(server);
        if (opening != null) {
            for (UUID player : opening.seats.keySet()) {
                traits.put(player, List.copyOf(opening.traits.traitsOf(player)));
            }
        }
        return traits;
    }

    /**
     * What the board would send this player now, read back through a client-side copy of it;
     * {@link SelfSelectComponent.View#NONE} for a player the opening does not concern.
     * 告示板此刻会发给该玩家的内容，通过它的客户端副本读回；与开局阶段无关的玩家为 {@link SelfSelectComponent.View#NONE}。
     */
    public static SelfSelectComponent.View shown(MinecraftServer server, ServerPlayerEntity player) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), server.getRegistryManager());
        try {
            SelfSelectService.board(server).writeSyncPacket(buf, player);
            SelfSelectComponent copy = new SelfSelectComponent(server.getScoreboard(), null);
            copy.applySyncPacket(buf);
            return copy.localView();
        } finally {
            buf.release();
        }
    }

    /**
     * A participant outside every talk group: no public chat, no faction chat, and the voice relay reaches nobody.
     * 不在任何可交流分组中的参与者：没有公共聊天，没有阵营聊天，语音转发也到不了任何人。
     */
    public static boolean silenced(@Nullable UUID player) {
        return SelfSelectComms.isParticipant(player) && SelfSelectComms.talkGroupOf(player) == null;
    }
}
