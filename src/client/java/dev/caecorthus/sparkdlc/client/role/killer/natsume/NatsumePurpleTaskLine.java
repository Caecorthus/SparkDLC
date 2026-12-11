package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Builds the line for one of 夏目安安's purple tasks (the tasks a Book Fangs victim is given when that hypnosis runs
 * out) in Wathe's top-left task list: the task name only, in her role colour {@link NatsumeRules#COLOR}, with no
 * seconds since purple tasks have no time limit. Wathe renders that list only for the local player, and the purple
 * mask comes from the owner-only {@code sparkdlc:natsume_anan_player} sync, so the client only restyles what the server
 * assigned. Called from the Bell Ringer's task-row mixin after the Echo line: an Echo wins over purple (the server also
 * drops purple tasks when an Echo lands).
 * 为 Wathe 左上角任务列表中夏目安安的紫色任务（书页尖牙的受害者在该次催眠结束时获得的任务）构造文本行：只有任务名，使用她的
 * 身份色 {@link NatsumeRules#COLOR}，紫色任务没有时限，因此不显示秒数。Wathe 只为本地玩家渲染该列表，紫色掩码来自仅拥有者同步的
 * {@code sparkdlc:natsume_anan_player}，因此客户端只重设服务端已分配任务的样式。由敲钟人的任务行 mixin 在回响文本之后调用：
 * 回响优先于紫色（回响落下时服务端也会清除紫色任务）。
 */
public final class NatsumePurpleTaskLine {
    private NatsumePurpleTaskLine() {
    }

    /**
     * Returns the replacement text when {@code task} is one of the local player's purple tasks, else {@code null}.
     * 当 {@code task} 是本地玩家的紫色任务之一时返回替换文本，否则返回 {@code null}。
     */
    public static @Nullable Text resolve(@Nullable PlayerMoodComponent.TrainTask task) {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || task == null || !NatsumeComponent.KEY.get(viewer).hasPurple(task.getType())) {
            return null;
        }
        // Wathe's getName() is the bare task type ("sleep"); its translation key is "task.<name>", as Wathe's own rows use.
        // Wathe 的 getName() 只是任务类型（"sleep"）；翻译键是 "task.<name>"，与 Wathe 自己的任务行相同。
        return Text.translatable("task." + task.getName()).withColor(NatsumeRules.COLOR);
    }
}
