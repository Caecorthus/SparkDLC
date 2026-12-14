package dev.caecorthus.sparkdlc.client.role.killer.timestealer;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerRules;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeTheftPlayerComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The curse's highlight (owner 2026-12-14, "窃时现在会高亮被窃时的玩家"): while a theft runs on a player, whoever cast it
 * sees that player outlined through walls in the Time Stealer's colour, without the instinct key. It belongs to the
 * curse, not to the role: the only input is the victim's {@code sparkdlc:time_theft} bit "you cast this", which the
 * server sends to the caster alone and clears when the curse ends (kill, Gift Watch cancel, Timekeeper, death, round
 * end). Same priority and hiding rules as the Seeker's breaker mark ({@code always(color, 95)}): not shown while the
 * viewer is not playing and alive or is swallowed, or while the target is a spectator, invisible to the viewer,
 * swallowed or hidden by a trait. The listener may run off the render thread (Entity Culling): it reads only the
 * component's volatile bit and synced entity state.
 * 诅咒的高亮（所有者 2026-12-14，“窃时现在会高亮被窃时的玩家”）：窃时在某名玩家身上进行期间，施咒者无需本能键就能以窃时者
 * 的颜色隔墙看到其描边。它属于诅咒而不属于职业：唯一的输入是受害者 {@code sparkdlc:time_theft} 中“由你施下”的标记，服务端
 * 只发给施咒者，并在诅咒结束（击杀、赠时怀表取消、计时员、死亡、对局结束）时清除。优先级与隐藏规则同搜寻者的损坏者标记
 * （{@code always(color, 95)}）：观察者未存活参与或被吞噬时不显示；目标为旁观者、对观察者隐身、被吞噬或被词条隐藏时不显示。
 * 该监听器可能不在渲染线程上运行（Entity Culling）：只读取组件的 volatile 标记与已同步的实体状态。
 */
public final class TimeTheftClientHighlight {
    /** Above the 90-level role outlines, below {@code skip()} (100). / 高于 90 级职业描边，低于 {@code skip()}（100）。 */
    static final int OUTLINE_PRIORITY = 95;
    private static boolean registered;

    private TimeTheftClientHighlight() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(TimeTheftClientHighlight::highlight);
    }

    /**
     * The curse's outline colour for {@code target}, or null: for the Conscience branch of the trait instinct hook,
     * which answers before Wathe dispatches {@link GetInstinctHighlight} and would otherwise hide it.
     * 该目标的诅咒描边颜色，或 null：供词条本能钩子的善良分支使用；该分支在 Wathe 派发 {@link GetInstinctHighlight} 之前就
     * 给出结果，否则会把它隐藏。
     */
    @Nullable
    public static Integer keylessColor(Entity target) {
        return highlight(target) == null ? null : TimeStealerRules.COLOR;
    }

    @Nullable
    private static GetInstinctHighlight.HighlightResult highlight(Entity target) {
        if (!(target instanceof PlayerEntity victim) || !SparkDlcServerConnection.isConfirmedServer()
                || !TimeTheftPlayerComponent.KEY.get(victim).castByViewer()) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || viewer == victim) {
            return null;
        }
        boolean shows = GameFunctions.isPlayerPlayingAndAlive(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(viewer)
                && !GameFunctions.isPlayerSpectatingOrCreative(victim)
                && !(victim.isInvisible() || victim.isInvisibleTo(viewer))
                && !NoellesTaotieSeekerBridge.isSwallowed(victim)
                && !SparkTraitsApi.isInstinctHidden(viewer, victim);
        return shows ? GetInstinctHighlight.HighlightResult.always(TimeStealerRules.COLOR, OUTLINE_PRIORITY) : null;
    }
}
