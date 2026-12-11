/*
 * Derived from StarRailExpress NRGameStateEvents (the hasDio branch of the game-start listener) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

/**
 * Dio's entrance (owner 2026-12-11: "有迪奥应该会播放一段迪奥跟承太郎之间的垃圾话"), as in StarRailExpress: 8 s after the deal
 * ({@link DioRules#ENTRANCE_DELAY_TICKS}), a round that has a Dio plays {@link SparkDlcSounds#DIO_ENTRANCE} to every
 * player of its world, spectators included, each at their own position (the clip is stereo, so it is not attenuated)
 * in the players category at {@link DioRules#ENTRANCE_VOLUME}. Everybody therefore learns that this round has a Dio,
 * which is what the clip is for.
 *
 * <p>Every round starts the countdown ({@code ON_FINISH_INITIALIZE}, after the roles are dealt); the role map is read
 * when it runs out, so the answer does not depend on the order of the round-start listeners, and no other role is
 * asked anything. A round that is no longer ACTIVE by then, or that was finalized meanwhile, plays nothing. The
 * countdown is counted in world ticks and is not saved: a server restart inside the 8 s drops the clip.</p>
 *
 * 迪奥的出场语音（所有者 2026-12-11：“有迪奥应该会播放一段迪奥跟承太郎之间的垃圾话”），与 StarRailExpress 相同：发牌后 8 秒
 * （{@link DioRules#ENTRANCE_DELAY_TICKS}），本局有迪奥时向该世界的每名玩家（包括旁观者）在其各自位置播放
 * {@link SparkDlcSounds#DIO_ENTRANCE}（音频为立体声，因此没有距离衰减），使用玩家音量分类，音量为
 * {@link DioRules#ENTRANCE_VOLUME}。因此所有人都会知道本局有迪奥，这正是这段语音的用意。
 *
 * <p>每一局都会开始倒计时（{@code ON_FINISH_INITIALIZE}，身份发放之后）；倒计时结束时才读取身份表，因此结果不依赖各开局监听的
 * 先后顺序，也不会向其他职业询问任何事。届时已不处于 ACTIVE 的对局，或期间已被结算的对局，不播放任何声音。倒计时按世界刻计数且
 * 不存档：在这 8 秒内重启服务器会丢掉这段语音。</p>
 */
public final class DioEntrance {
    /** World → ticks left until the clip; server thread only. / 世界 → 距离播放还剩的刻数；仅服务器线程访问。 */
    private static final Map<RegistryKey<World>, Integer> COUNTDOWNS = new HashMap<>();
    private static boolean registered;

    private DioEntrance() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                begin(serverWorld);
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                cancel(serverWorld);
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(DioEntrance::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> COUNTDOWNS.clear());
    }

    /** The round of {@code world} was just dealt: the countdown starts over. / {@code world} 的对局刚发完牌：倒计时重新开始。 */
    public static void begin(ServerWorld world) {
        COUNTDOWNS.put(world.getRegistryKey(), DioRules.ENTRANCE_DELAY_TICKS);
    }

    /** The round of {@code world} is over: nothing is played any more. / {@code world} 的对局已结束：不再播放。 */
    public static void cancel(ServerWorld world) {
        COUNTDOWNS.remove(world.getRegistryKey());
    }

    /** One tick of {@code world}; the last one of a countdown plays the clip. / {@code world} 的一刻；倒计时的最后一刻播放语音。 */
    public static void tick(ServerWorld world) {
        if (COUNTDOWNS.isEmpty()) {
            return;
        }
        RegistryKey<World> key = world.getRegistryKey();
        Integer left = COUNTDOWNS.get(key);
        if (left == null) {
            return;
        }
        if (left > 1) {
            COUNTDOWNS.put(key, left - 1);
            return;
        }
        COUNTDOWNS.remove(key);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || !hasDio(game)) {
            return;
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.playSoundToPlayer(SparkDlcSounds.DIO_ENTRANCE, SoundCategory.PLAYERS, DioRules.ENTRANCE_VOLUME, 1.0F);
        }
    }

    /** Whether the round's role map holds a Dio, alive or not. / 本局身份表中是否有迪奥，无论存活与否。 */
    private static boolean hasDio(GameWorldComponent game) {
        for (Role role : game.getRoles().values()) {
            if (DioRules.isDio(role)) {
                return true;
            }
        }
        return false;
    }
}
