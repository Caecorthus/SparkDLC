package dev.caecorthus.sparkdlc.item.lethalmark;

import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Next-hit sight (owner 2026-12-14, "侠客/巨幕 能够透视下一击会被自己杀死的玩家"): a player whose next hit with a two-hit
 * weapon would kill sees that victim outlined through walls. The pending marks belong to the weapons, not to a role (the
 * iron rule): the Blade of Justice's 5 s window and the Dream axe's 30 s window each register a {@link Source} that
 * reads the weapon's own state, so whoever landed the marking hit sees the mark, whatever their role. A mark lasts while
 * its window is open, the round is active, the attacker is playing and alive, and the victim is a living participant in
 * the attacker's world; a window the weapon itself closes (the killing hit, a new first hit on someone else, the Dream
 * mask's start) ends it at the next tick. Only pending pair marks count: a weapon that kills in one hit (the masked
 * axe) marks nobody. Both damage modes show it: on the body-health pool the marked hit is still the pair's killing
 * blow by rule, even when it lands as damage.
 *
 * <p>Server state is the last list sent to each player, kept on the server thread; at the end of each server tick the
 * list is recomputed from the sources and sent to its player only when it changed ({@link LethalMarksS2CPayload}).
 * Nothing is saved.</p>
 *
 * 下一击透视（所有者 2026-12-14，「侠客/巨幕 能够透视下一击会被自己杀死的玩家」）：用两击武器再打一下就能杀死某人的玩家，会隔墙
 * 看到该受害者的描边。待定标记属于武器而不属于职业（铁令）：义之剑的 5 秒窗口与巨幕铁斧的 30 秒窗口各自登记一个
 * {@link Source}，只读取武器自身的状态，因此无论职业，打出标记一击的人都能看到标记。标记在以下条件同时成立时存在：窗口未结束、
 * 对局进行中、出手者在局存活、受害者是出手者所在世界中存活的参与者；武器自己关闭窗口（致命一击、对另一人的新第一击、巨幕面具
 * 生效）后，标记在下一刻结束。只计算成对的待定标记：一击必杀的武器（戴面具时的铁斧）不标记任何人。两种伤害模式下都显示：在部位
 * 血量池上，被标记者挨的下一击按规则仍是这一对命中中的致命一击，即使它只造成伤害。
 *
 * <p>服务端状态是发给每名玩家的上一份名单，只在服务端线程上读写；每个服务端刻结束时由各来源重新计算名单，仅在变化时发给该玩家
 * （{@link LethalMarksS2CPayload}）。不保存任何数据。</p>
 */
public final class LethalMarks {
    /**
     * One weapon's pending pair marks: the victims {@code attacker}'s next hit with that weapon would kill at world
     * tick {@code now}. Reads the weapon's own state only, never a role. Server thread.
     * 一件武器的待定成对标记：在世界刻 {@code now}，{@code attacker} 用这件武器再打一下就会被杀死的受害者。只读取武器自身的状态，
     * 从不读取职业。服务端线程。
     */
    @FunctionalInterface
    public interface Source {
        Collection<UUID> pendingVictims(ServerPlayerEntity attacker, long now);
    }

    private static final List<Source> SOURCES = new ArrayList<>();
    private static final Map<UUID, List<UUID>> SENT = new HashMap<>();
    private static boolean registered;

    private LethalMarks() {
    }

    /** Adds a weapon's marks; called once by the weapon's feature at start-up. / 登记一件武器的标记；由该武器的功能在启动时调用一次。 */
    public static synchronized void registerSource(Source source) {
        SOURCES.add(source);
    }

    /**
     * The end-of-tick sync and its cleanup on join, disconnect and server stop. Only sends packets and edits its own
     * map. / 刻末同步，以及加入、断线与服务器停止时的清理。只发送数据包并修改自身的映射。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(LethalMarks::sync);
        // A rejoining player starts with an empty client list; drop what was sent so the next tick sends it again.
        // 重新加入的玩家客户端名单为空；丢弃已发送记录，使下一刻重新发送。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> SENT.remove(handler.player.getUuid()));
        ServerDisconnectCleanup.register((player, server) -> SENT.remove(player.getUuid()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SENT.clear());
    }

    /**
     * The living participants {@code attacker}'s next hit would kill now, in source order, without duplicates; empty
     * outside an active round or while the attacker is not playing and alive. Server thread.
     * {@code attacker} 此刻再打一下就会杀死的存活参与者，按来源顺序且不重复；不在进行中的对局里或出手者不在局存活时为空。服务端线程。
     */
    public static List<UUID> victimsOf(ServerPlayerEntity attacker) {
        ServerWorld world = attacker.getServerWorld();
        if (SOURCES.isEmpty()
                || GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !GameFunctions.isPlayerPlayingAndAlive(attacker)) {
            return List.of();
        }
        long now = world.getTime();
        Set<UUID> found = null;
        for (Source source : SOURCES) {
            for (UUID id : source.pendingVictims(attacker, now)) {
                if (id.equals(attacker.getUuid()) || found != null && found.contains(id)) {
                    continue;
                }
                PlayerEntity victim = world.getPlayerByUuid(id);
                if (victim != null && GameFunctions.isPlayerPlayingAndAlive(victim)) {
                    if (found == null) {
                        found = new LinkedHashSet<>();
                    }
                    found.add(id);
                }
            }
        }
        return found == null ? List.of() : List.copyOf(found);
    }

    private static void sync(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            List<UUID> victims = victimsOf(player);
            List<UUID> sent = SENT.getOrDefault(player.getUuid(), List.of());
            if (victims.equals(sent) || !ServerPlayNetworking.canSend(player, LethalMarksS2CPayload.ID)) {
                continue;
            }
            if (victims.isEmpty()) {
                SENT.remove(player.getUuid());
            } else {
                SENT.put(player.getUuid(), victims);
            }
            ServerPlayNetworking.send(player, new LethalMarksS2CPayload(victims));
        }
    }
}
