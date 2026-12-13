/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles MapStatusBarRuntime (THIRST and
 * POLLUTION rows), licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * The original renders a custom client HUD row; here the values surface through one per-player
 * vanilla boss bar, the server-native feedback channel, with every interval of the original kept.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;

/**
 * The map status bars of the desert hotel (thirst) and the sewers (pollution). Values run 0..20.
 * <p>
 * 沙漠旅馆口渴条与下水道污染条，取值 0..20：
 * <ul>
 * <li>口渴：露天每 25 秒 −1、疾跑每 30 秒 −1、泡在水里每 20 秒 +1；饮用水泵瓶 +10、其他饮品 +4；归零死于 sparkdlc:thirst。</li>
 * <li>污染：从 0 起，泡水每 15 秒 +1、下雨每 8 秒 +1；满值时每秒 −0.05 真实心情、每 5 秒续缓慢 I 与失明 II。杀手阵营不追踪，与原版一致；污染条永不致死。</li>
 * </ul>
 * The killer-team exemption of the original pollution row uses {@code canUseKiller()}, Wathe's
 * closest equivalent of the original killer-team query. 原版污染条的杀手阵营豁免采用 Wathe 最接近的 canUseKiller()。
 */
final class SceneBars {
    static final int MAX = 20;
    static final int WATER_BOTTLE_THIRST = 10;
    static final int OTHER_DRINK_THIRST = 4;

    private final ServerWorld world;
    private final boolean thirst;
    private final boolean enabled;
    private final Map<UUID, State> states = new HashMap<>();

    SceneBars(ServerWorld world, String mapStatusBar) {
        this.world = world;
        this.thirst = "THIRST".equalsIgnoreCase(mapStatusBar);
        this.enabled = thirst || "POLLUTION".equalsIgnoreCase(mapStatusBar);
    }

    boolean active() {
        return enabled;
    }

    boolean isThirst() {
        return thirst && enabled;
    }

    private boolean tracked(ServerPlayerEntity player) {
        if (!active()) return false;
        if (!thirst) {
            Role role = GameWorldComponent.KEY.get(world).getRole(player);
            if (role != null && role.canUseKiller()) return false;
        }
        return true;
    }

    private State stateOf(ServerPlayerEntity player) {
        return states.computeIfAbsent(player.getUuid(), id -> new State());
    }

    void tick(List<ServerPlayerEntity> players) {
        if (!active()) return;
        long now = world.getTime();
        boolean raining = world.isRaining();
        for (ServerPlayerEntity player : players) {
            if (!tracked(player)) continue;
            State state = stateOf(player);
            if (thirst) tickThirst(player, state);
            else tickPollution(player, state, raining);
            if (thirst && state.value <= 0) {
                states.remove(player.getUuid());
                state.detach();
                SceneDeaths.strike(player, true, null, SceneDeaths.THIRST, true);
                continue;
            }
            if (now % 20 == 0 || state.dirty) state.sync(player);
        }
        if (now % 100 == 0) {
            Iterator<UUID> iterator = states.keySet().iterator();
            while (iterator.hasNext()) {
                UUID id = iterator.next();
                boolean present = false;
                for (ServerPlayerEntity player : players) {
                    if (player.getUuid().equals(id)) { present = true; break; }
                }
                if (!present) {
                    states.get(id).detach();
                    iterator.remove();
                }
            }
        }
    }

    private void tickThirst(ServerPlayerEntity player, State state) {
        // Height maps reflect roof changes before queued light updates finish.
        int roof = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING,
                player.getBlockX(), player.getBlockZ());
        if (roof <= player.getEyeY()) {
            if (++state.skyTicks >= 25 * 20) {
                state.skyTicks = 0;
                state.change(-1);
            }
        } else {
            state.skyTicks = 0;
        }
        // Sprint drain of the original: any actual sprint movement, not only in water. / 原版疾跑消耗：任何实际疾跑移动。
        var movement = player.getVelocity();
        if (player.isSprinting() && movement.x * movement.x + movement.z * movement.z > 0.01) {
            if (++state.sprintTicks >= 30 * 20) {
                state.sprintTicks = 0;
                state.change(-1);
            }
        } else {
            state.sprintTicks = 0;
        }
        if (player.isInsideWaterOrBubbleColumn() || player.isSubmergedInWater()) {
            if (++state.waterTicks >= 20 * 20) {
                state.waterTicks = 0;
                state.change(1);
            }
        } else {
            state.waterTicks = 0;
        }
    }

    private void tickPollution(ServerPlayerEntity player, State state, boolean raining) {
        if (player.isInsideWaterOrBubbleColumn() || player.isSubmergedInWater()) {
            if (++state.waterTicks >= 15 * 20) {
                state.waterTicks = 0;
                state.change(1);
            }
        } else {
            state.waterTicks = 0;
        }
        if (raining) {
            if (++state.skyTicks >= 8 * 20) {
                state.skyTicks = 0;
                state.change(1);
            }
        } else {
            state.skyTicks = 0;
        }
        if (state.value >= MAX) {
            if (++state.indoorTicks >= 20) {
                state.indoorTicks = 0;
                Role role = GameWorldComponent.KEY.get(world).getRole(player);
                if (role != null && role.getMoodType() == Role.MoodType.REAL) {
                    var mood = PlayerMoodComponent.KEY.get(player);
                    mood.setMood(Math.max(0.0F, mood.getMood() - 0.05F));
                }
            }
            if (++state.passiveTicks >= 100) {
                state.passiveTicks = 0;
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 120, 0, false, false, true));
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 120, 1, false, false, true));
            }
        } else {
            state.indoorTicks = 0;
            state.passiveTicks = 0;
        }
    }

    // ------------------------------------------------------------------------------------------------------------
    // Writes / 写入
    // ------------------------------------------------------------------------------------------------------------

    /** Restores one bottle of water. / 恢复一瓶水的口渴值。 */
    void drinkWater(ServerPlayerEntity player) {
        add(player, WATER_BOTTLE_THIRST);
    }

    /** Restores a generic drink. / 恢复普通饮品的口渴值。 */
    void drinkOther(ServerPlayerEntity player) {
        add(player, OTHER_DRINK_THIRST);
    }

    private void add(ServerPlayerEntity player, int delta) {
        if (!thirst || !active() || !tracked(player)) return;
        State state = stateOf(player);
        state.change(delta);
        if (state.value <= 0) {
            states.remove(player.getUuid());
            state.detach();
            SceneDeaths.strike(player, true, null, SceneDeaths.THIRST, true);
            return;
        }
        state.sync(player);
    }

    /** Test introspection: the tracked value of one player, or -1 when untracked. / 测试内省：玩家的追踪值，未追踪为 -1。 */
    int value(ServerPlayerEntity player) {
        State state = states.get(player.getUuid());
        return state == null ? -1 : state.value;
    }

    /** Test hook: preloads the sky timer of one player so the next interval closes within ticks. / 测试钩子：预置玩家的露天计时，让下一周期在数 tick 内结算。 */
    void preloadSkyTimer(ServerPlayerEntity player, int ticks) {
        stateOf(player).skyTicks = ticks;
    }

    void close() {
        for (State state : states.values()) state.detach();
        states.clear();
    }

    // ------------------------------------------------------------------------------------------------------------
    // Per-player state and its boss bar / 玩家状态与 boss 条
    // ------------------------------------------------------------------------------------------------------------

    private final class State {
        private int value = thirst ? MAX : 0;
        private int skyTicks;
        private int sprintTicks;
        private int waterTicks;
        private int indoorTicks;
        private int passiveTicks;
        private boolean dirty = true;
        private int lastSynced = -1;
        private ServerBossBar bar;

        private void change(int delta) {
            int next = Math.max(0, Math.min(MAX, value + delta));
            if (next != value) {
                value = next;
                dirty = true;
            }
        }

        private void sync(ServerPlayerEntity player) {
            if (bar == null) {
                String key = thirst ? "message.sparkdlc.scene.bar.thirst" : "message.sparkdlc.scene.bar.pollution";
                bar = new ServerBossBar(Text.translatable(key, value, MAX),
                        thirst ? BossBar.Color.BLUE : BossBar.Color.GREEN, BossBar.Style.PROGRESS);
                bar.setDarkenSky(false);
                bar.setDragonMusic(false);
                bar.setThickenFog(false);
            }
            if (lastSynced != value || dirty) {
                bar.setName(Text.translatable(thirst ? "message.sparkdlc.scene.bar.thirst" : "message.sparkdlc.scene.bar.pollution", value, MAX));
                bar.setPercent(thirst ? value / (float) MAX : Math.max(0.001F, value / (float) MAX));
                lastSynced = value;
                dirty = false;
            }
            if (!bar.getPlayers().contains(player)) {
                bar.clearPlayers();
                bar.addPlayer(player);
            }
        }

        private void detach() {
            if (bar != null) {
                bar.clearPlayers();
                bar.setVisible(false);
            }
        }
    }
}
