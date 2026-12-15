package dev.caecorthus.sparkdlc.voice;

import de.maxhenkel.voicechat.api.ServerPlayer;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.packets.MicrophonePacket;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Runs the plugin's self-select relay on one microphone packet against a stand-in voice server, for the game tests
 * of the opening's communication rules. It sits in the plugin's runtime package to reach the package-private handler,
 * and keeps every Simple Voice Chat type to itself, so those tests name none. No real voice server is involved: the
 * stand-ins only answer what the handler asks (a speaker, a connection per player, a packet to relay) and keep what
 * it does (the cancel, each connection lookup, each packet handed over).
 * 针对一个替身语音服务端，在单个麦克风包上运行插件的自选转发，供开局阶段交流规则的游戏测试使用。它位于插件的运行时包中以便访问
 * 包内可见的处理器，并把所有 Simple Voice Chat 类型留在自己内部，因此那些测试不引用其中任何一个。不涉及真实的语音服务端：替身只
 * 回答处理器询问的内容（说话者、每名玩家的连接、待转发的语音包），并记下它做了什么（取消、每次连接查询、每个交出的语音包）。
 */
public final class SelfSelectVoiceRelayProbe {
    /** The voice chat state of one player, as the stand-in server reports it. / 替身服务端报告的某名玩家的语音状态。 */
    public enum Line {
        /** The voice server keeps no state for the player: no connection object. / 语音服务端没有该玩家的状态：没有连接对象。 */
        UNKNOWN,
        /** A connection object exists, but the player's voice chat never connected. / 有连接对象，但该玩家的语音从未连上。 */
        NOT_CONNECTED,
        /** Connected, with the voice chat switched off (deafened). / 已连接，但关闭了语音（不收听）。 */
        SWITCHED_OFF,
        /** Connected and listening. / 已连接且在收听。 */
        LISTENING
    }

    /**
     * What the handler did with one packet: whether it cancelled the ordinary routing, who it handed the relayed
     * packet over for, and how often it looked each player's connection up.
     * 处理器对一个语音包做了什么：是否取消了常规路由、把转发包交给了谁，以及查询每名玩家连接的次数。
     */
    public record Relay(boolean cancelled, List<UUID> sentTo, Map<UUID, Integer> lookups) {
    }

    private SelfSelectVoiceRelayProbe() {
    }

    /** One microphone packet of {@code speaker}; a player missing from {@code lines} is {@link Line#UNKNOWN}. / {@code speaker} 的一个麦克风包；{@code lines} 中没有的玩家视为 {@link Line#UNKNOWN}。 */
    public static Relay speak(UUID speaker, Map<UUID, Line> lines) {
        boolean[] cancelled = new boolean[1];
        List<UUID> sentTo = new ArrayList<>();
        Map<UUID, Integer> lookups = new LinkedHashMap<>();
        Map<Object, UUID> owners = new IdentityHashMap<>();

        StaticSoundPacket relayed = standIn(StaticSoundPacket.class, (proxy, method, args) -> unexpected(method.getName()));
        StaticSoundPacket.Builder<?> builder = standIn(StaticSoundPacket.Builder.class, (proxy, method, args) ->
                method.getName().equals("build") ? relayed : unexpected(method.getName()));
        MicrophonePacket packet = standIn(MicrophonePacket.class, (proxy, method, args) ->
                method.getName().equals("staticSoundPacketBuilder") ? builder : unexpected(method.getName()));
        VoicechatServerApi api = standIn(VoicechatServerApi.class, (proxy, method, args) -> {
            if (method.getName().equals("getConnectionOf") && args[0] instanceof UUID player) {
                lookups.merge(player, 1, Integer::sum);
                Line line = lines.getOrDefault(player, Line.UNKNOWN);
                if (line == Line.UNKNOWN) {
                    return null;
                }
                VoicechatConnection connection = connection(player, line);
                owners.put(connection, player);
                return connection;
            }
            if (method.getName().equals("sendStaticSoundPacketTo") && args[1] == relayed) {
                sentTo.add(owners.get(args[0]));
                return null;
            }
            return unexpected(method.getName());
        });
        VoicechatConnection sender = connection(speaker, Line.LISTENING);
        MicrophonePacketEvent event = standIn(MicrophonePacketEvent.class, (proxy, method, args) -> switch (method.getName()) {
            case "getSenderConnection" -> sender;
            case "getReceiverConnection" -> null;
            case "getPacket" -> packet;
            case "getVoicechat" -> api;
            case "isCancellable" -> true;
            case "isCancelled" -> cancelled[0];
            case "cancel" -> cancelled[0] = true;
            default -> unexpected(method.getName());
        });

        new SparkDlcVoiceChatPlugin().relaySelfSelectSpeaker(event);
        return new Relay(cancelled[0], List.copyOf(sentTo), Map.copyOf(lookups));
    }

    private static VoicechatConnection connection(UUID player, Line line) {
        ServerPlayer who = standIn(ServerPlayer.class, (proxy, method, args) ->
                method.getName().equals("getUuid") ? player : unexpected(method.getName()));
        return standIn(VoicechatConnection.class, (proxy, method, args) -> switch (method.getName()) {
            case "getPlayer" -> who;
            case "isConnected" -> line != Line.NOT_CONNECTED;
            case "isDisabled" -> line == Line.SWITCHED_OFF;
            default -> unexpected(method.getName());
        });
    }

    private static <T> T standIn(Class<T> type, InvocationHandler answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> type.getSimpleName() + " stand-in";
                };
            }
            return answers.invoke(proxy, method, args);
        }));
    }

    private static Object unexpected(String method) {
        throw new UnsupportedOperationException("the relay is not expected to call " + method);
    }
}
