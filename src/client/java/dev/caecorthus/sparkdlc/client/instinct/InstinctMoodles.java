package dev.caecorthus.sparkdlc.client.instinct;

import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctSuppressionClientHooks;
import dev.caecorthus.sparkdlc.client.hud.moodle.MoodleEffectsScreen;
import dev.caecorthus.sparkdlc.client.input.InstinctKeyController;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.windspirit.WindSpiritInstinctClientRules;
import dev.caecorthus.sparkdlc.client.role.killer.saboteur.SaboteurInstinctClientRules;
import dev.caecorthus.sparkdlc.instinct.InstinctMoodleEffects;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The two instinct moodles of the status-effect row (owner 2026-12-13): 本能 while the local player's instinct sight is
 * on ("你的直觉会帮助你分辨敌友。"), the debuff 本能屏蔽 while it is blocked ("你的本能不再发挥作用了。保持警惕。"). Neither
 * is a status effect anyone has: once per client tick this class decides which one, if any, the row shows, and the
 * row puts it first, before every other badge (owner 2026-12-13: "这两个占据绝对优先（一定是第一个显示）").
 * <p>Only for a living player in a round whose role has instinct sight at all ({@link #hasInstinct}): with the key
 * held and nothing blocking it, Wathe's killer gate (with the native grants of {@link #nativeInstinctRights}) or one of
 * {@link InstinctLightRoles} would light their instinct. Then:
 * <ul>
 * <li>本能屏蔽 when instinct would not work even with the key held: any gate of Wathe's two keyed instinct entries
 * (reality anchor, Barbarian smoke, Control Expert, 禁止光明, Fear, hypnosis, ...), an input lock on the key (stun,
 * time stop, Cooling Oil, drone), or the witches' Obscure or a Taotie swallow. Shown whether or not the key is held:
 * the player learns their instinct is gone before they reach for it.</li>
 * <li>本能 when the same chain, with the real key, lights instinct now.</li>
 * </ul>
 * A per-target release (the sabotage Blackout, the USEC cloak) only acts inside a highlight evaluation and is no block
 * here. Roles whose only instinct is their own role outline (no instinct light) get neither moodle. While Wathe's
 * inventory or the effects screen is open the moodle keeps what it showed (opening a screen releases the key), so the
 * description can be read there in hold mode too. Display only;
 * decided by the client, like all of Wathe's instinct. Client thread only.
 * 状态效果行的两个本能 moodle（所有者 2026-12-13）：本地玩家开启本能透视时为“本能”（“你的直觉会帮助你分辨敌友。”），
 * 本能透视被屏蔽时为负面效果“本能屏蔽”（“你的本能不再发挥作用了。保持警惕。”）。它们都不是任何人身上真的有的状态效果：
 * 本类每个客户端刻决定效果行显示其中哪一个（或都不显示），效果行把它排在所有其他徽章之前（所有者 2026-12-13：
 * “这两个占据绝对优先（一定是第一个显示）”）。
 * <p>仅针对对局中存活、且职业确实拥有本能透视的玩家（{@link #hasInstinct}）：按住本能键且无任何屏蔽时，Wathe 的杀手入口或
 * {@link InstinctLightRoles} 之一会点亮其本能（杀手入口含 {@link #nativeInstinctRights} 的原生授权）。此时：
 * <ul>
 * <li>即使按住本能键本能也无法生效时为“本能屏蔽”：Wathe 两个按键本能入口上的任一拦截（现实稳定锚、野人烟雾、控场专家、禁止光明、
 * 恐惧、催眠等）、本能键上的输入锁（定身、时停、风油精、无人机），或魔女的障眼、饕餮吞噬。无论是否按住本能键都显示：玩家在伸手
 * 使用本能之前就知道它已失效。</li>
 * <li>同一条判断链以真实按键状态此刻点亮本能时为“本能”。</li>
 * </ul>
 * 针对单个目标的松键（破坏的熄灯、USEC 隐蔽）只在高亮求值内部生效，这里不算屏蔽。只有职业自有描边、没有本能亮度的职业两个
 * moodle 都不会获得。Wathe 背包或效果界面打开期间，moodle 保持打开前的显示（打开界面会松开按键），因此按住模式下也能在那里查看描述。仅用于展示；与 Wathe 的全部本能一样由客户端判定。仅限客户端线程。
 */
public final class InstinctMoodles {
    private enum State {
        NONE,
        ON,
        BLOCKED
    }

    private static State state = State.NONE;
    private static boolean probingRights;
    private static StatusEffectInstance onInstance;
    private static StatusEffectInstance blockedInstance;
    private static boolean registered;

    private InstinctMoodles() {
    }

    /** Client init: the end-of-tick decision and the disconnect reset. / 客户端初始化：刻末判定与断线重置。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(InstinctMoodles::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> state = State.NONE);
    }

    /**
     * The moodle the row shows now, as an infinite effect instance: none, 本能 or 本能屏蔽.
     * 效果行此刻显示的 moodle，以无限时长的效果实例表示：无、“本能”或“本能屏蔽”。
     */
    public static List<StatusEffectInstance> shown() {
        return switch (state) {
            case NONE -> List.of();
            case ON -> List.of(onInstance());
            case BLOCKED -> List.of(blockedInstance());
        };
    }

    /** Whether {@code type} is one of the two instinct moodles, which always come first. / 是否为总排在最前的两个本能 moodle 之一。 */
    public static boolean isPinned(RegistryEntry<StatusEffect> type) {
        return type.value() == InstinctMoodleEffects.instinct().value()
                || type.value() == InstinctMoodleEffects.instinctBlocked().value();
    }

    /**
     * True while {@link #hasInstinct} asks: {@code InstinctMoodleProbeMixin} then answers Wathe's two keyed instinct
     * entries as if the key were held and nothing blocked it.
     * {@link #hasInstinct} 询问期间为 true：{@code InstinctMoodleProbeMixin} 此时按“按住本能键且无任何屏蔽”回答 Wathe 的两个
     * 按键本能入口。
     */
    public static boolean probingRights() {
        return probingRights;
    }

    /**
     * The killer entry's answer during the rights probe: what Wathe's body and the HEAD grants on it would answer with
     * the key held: a living killer (Wathe's {@code isKiller}, Impostor included), the Wind Spirit
     * ({@code WindSpiritInstinctMixin}) and the promoted Saboteur wraith ({@code SaboteurInstinctMixin}).
     * 权限探测期间杀手入口的回答：按住本能键时 Wathe 的方法体及其上的 HEAD 授权会给出的结果：存活的杀手（Wathe 的
     * {@code isKiller}，含内鬼）、风精灵（{@code WindSpiritInstinctMixin}）与晋升的破坏者冤魂（{@code SaboteurInstinctMixin}）。
     */
    public static boolean nativeInstinctRights() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return false;
        }
        boolean alive = WatheClient.isPlayerPlayingAndAlive();
        if (alive && WatheClient.isKiller()) {
            return true;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        Identifier roleId = role == null ? null : role.identifier();
        boolean confirmed = SparkDlcServerConnection.isConfirmedServer();
        boolean promoted = WraithClientState.isPromoted(player);
        return WindSpiritInstinctClientRules.shouldEnableNativeInstinct(roleId, confirmed, alive, promoted, true)
                || SaboteurInstinctClientRules.shouldEnableNativeInstinct(false, roleId, confirmed,
                WraithClientState.isActive(player), promoted, true);
    }

    static void tick(MinecraftClient client) {
        State next = decide(client);
        // Opening a screen releases every key, so in hold mode 本能 would vanish the moment the inventory opens and its
        // description could never be read there: while Wathe's inventory or the effects screen is open the moodle
        // keeps what it showed, unless the player is no longer in the round. / 打开界面会松开所有按键，按住模式下“本能”会在
        // 打开背包的瞬间消失，描述也就无法在那里查看：Wathe 背包或效果界面打开期间，moodle 保持打开前的显示，除非玩家已不在对局中。
        if (next != State.NONE || !holdsWhileOpen(client)) {
            state = next;
        }
    }

    private static boolean holdsWhileOpen(MinecraftClient client) {
        return (client.currentScreen instanceof LimitedInventoryScreen
                || client.currentScreen instanceof MoodleEffectsScreen)
                && client.player != null && WatheClient.isPlayerPlayingAndAlive();
    }

    private static State decide(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || WatheClient.instinctKeybind == null
                || !WatheClient.isPlayerPlayingAndAlive() || !hasInstinct()) {
            return State.NONE;
        }
        boolean works = InstinctKeyController.askWithKeyHeld(InstinctMoodles::lit)
                && !WitchInstinctSuppressionClientHooks.shouldSuppressInstinctHighlight()
                && !WitchInstinctSuppressionClientHooks.shouldSuppressSwallowedInstinctHighlight(player);
        if (!works) {
            return State.BLOCKED;
        }
        return lit() ? State.ON : State.NONE;
    }

    /** Whether the local player's role has instinct sight at all (see the class comment). / 本地玩家的职业是否拥有本能透视。 */
    static boolean hasInstinct() {
        probingRights = true;
        try {
            return lit();
        } finally {
            probingRights = false;
        }
    }

    /** The instinct-light chain of {@code InstinctLightGateMixin}: Wathe's killer gate, then the mod's roles. / 本能亮度链。 */
    private static boolean lit() {
        return WatheClient.isInstinctEnabledAndIsKiller() || InstinctLightRoles.lightsInstinct();
    }

    private static StatusEffectInstance onInstance() {
        if (onInstance == null) {
            onInstance = display(InstinctMoodleEffects.instinct());
        }
        return onInstance;
    }

    private static StatusEffectInstance blockedInstance() {
        if (blockedInstance == null) {
            blockedInstance = display(InstinctMoodleEffects.instinctBlocked());
        }
        return blockedInstance;
    }

    private static StatusEffectInstance display(RegistryEntry<StatusEffect> type) {
        return new StatusEffectInstance(type, StatusEffectInstance.INFINITE, 0, false, false, true);
    }
}
