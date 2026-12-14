package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Client seam: 夏目安安's task-mark outline, one Wathe {@link GetInstinctHighlight} listener. While a living 夏目安安
 * holds the instinct key, every player her skill 1 marked ({@code NatsumeComponent#hasTaskMark}, synced to her alone)
 * is outlined in {@link NatsumeRules#TASK_MARK_COLOR} pink instead of the killer green. A keyed answer at
 * {@link #PRIORITY}: above the always-on lethal and time-theft marks (95) and the Seeker mark (95), so her pink shows
 * while she holds the key, and below Wathe's {@code skip()} (100), so every hide still wins; it answers
 * only while the key is held, so a key-up frame never masks a lower always-on outline. Wathe may call this off the
 * client thread (Entity Culling): it reads only the immutable marked set behind a volatile field and synced
 * components. Presentation only; the server alone marks, pays and clears.
 * 客户端接缝：夏目安安的任务标记描边，唯一一个 Wathe {@link GetInstinctHighlight} 监听器。存活的夏目安安按住本能键时，被她的
 * 技能一标记的每名玩家（{@code NatsumeComponent#hasTaskMark}，只同步给她本人）以 {@link NatsumeRules#TASK_MARK_COLOR} 粉色描边，
 * 取代杀手的绿色。按键型答复，优先级 {@link #PRIORITY}：高于常亮的致命标记与偷时标记（95）以及搜寻者标记（95），使她按住按键时显示粉色；
 * 低于 Wathe 的 {@code skip()}（100），因此所有隐藏仍然优先；只在按住按键时作答，松开按键的帧不会遮住更低优先级的常亮描边。Wathe 可能在客户端线程之外（Entity Culling）调用本方法：
 * 它只读取 volatile 字段后的不可变标记集合与已同步的组件。仅用于展示；标记、奖励与清除只由服务端决定。
 */
public final class NatsumeTaskMarkInstinctHooks {
    public static final int PRIORITY = 97;
    private static boolean registered;

    private NatsumeTaskMarkInstinctHooks() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(NatsumeTaskMarkInstinctHooks::highlight);
    }

    /**
     * For the trait instinct hook ({@code WatheClientMixin}), whose effective-killer branch answers with alignment and
     * disguise colours before Wathe dispatches the event: the pink when {@code target} carries the viewer's task mark
     * and the event's winning verdict is this keyed pink (so a skip() veto or any higher answer still wins), else null.
     * Asks the event only for a marked target. / 供词条本能钩子（{@code WatheClientMixin}）使用：其有效杀手分支会在 Wathe
     * 派发事件之前给出阵营与伪装颜色。当目标带有观察者的任务标记、且事件的胜出裁决正是这道按键粉色时返回粉色（因此 skip()
     * 否决或任何更高的答复仍然优先），否则返回 null。只对被标记的目标询问事件。
     */
    public static @Nullable Integer winningPink(PlayerEntity viewer, PlayerEntity target) {
        if (!NatsumeComponent.KEY.get(viewer).hasTaskMark(target.getUuid())) {
            return null;
        }
        GetInstinctHighlight.HighlightResult verdict = GetInstinctHighlight.EVENT.invoker().getHighlight(target);
        return verdict != null && !verdict.isSkip() && verdict.requiresKeybind()
                && verdict.color() == NatsumeRules.TASK_MARK_COLOR ? NatsumeRules.TASK_MARK_COLOR : null;
    }

    /**
     * Wathe listener; {@code null} means "no opinion". The marked-set read comes first: it is empty on every client
     * but a marking 夏目安安's, so this per-entity, per-frame path leaves at once for everyone else.
     * Wathe 监听器；{@code null} 表示不作答。先读标记集合：除正在标记的夏目安安外，所有客户端上它都为空，因此这条逐实体、
     * 逐帧的路径对其他人立即返回。
     */
    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity target) {
        if (!(target instanceof PlayerEntity targetPlayer)) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || targetPlayer == viewer || viewer.getWorld() == null
                || !NatsumeComponent.KEY.get(viewer).hasTaskMark(targetPlayer.getUuid())) {
            return null;
        }
        if (!SparkDlcServerConnection.isConfirmedServer()
                || !WatheClient.isInstinctEnabled()
                || !NatsumeRules.isNatsume(GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer))
                || !GameFunctions.isPlayerPlayingAndAlive(viewer)
                || GameFunctions.isPlayerSpectatingOrCreative(viewer)
                || NoellesTaotieSeekerBridge.isSwallowed(viewer)) {
            return null;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(targetPlayer)
                || GameFunctions.isPlayerSpectatingOrCreative(targetPlayer)
                || targetPlayer.isInvisible() || targetPlayer.isInvisibleTo(viewer)
                || NoellesTaotieSeekerBridge.isSwallowed(targetPlayer)
                || SparkTraitsApi.isInstinctHidden(viewer, targetPlayer)) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.withKeybind(NatsumeRules.TASK_MARK_COLOR, PRIORITY);
    }
}
