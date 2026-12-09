package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import dev.caecorthus.sparkdlc.client.mapedit.MapEditClientState;
import dev.doctor4t.wathe.client.gui.screen.MapVotingScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Editors never see the vote. Wathe opens {@link MapVotingScreen} for every client the moment voting becomes
 * active — including players who are inside a map editing session, where a match vote is noise they cannot act
 * on and must never be interrupted by. Every open path funnels through {@code MinecraftClient.setScreen}: the
 * automatic open, the vote keybind and the forced roulette screen alike. Filtering that one seam covers all of
 * them, while {@code setScreen(null)} closes and every other screen pass through untouched. The session check
 * includes the opening window: the membership already exists server-side while the copy still loads.
 * 编辑者永远看不到投票。Wathe 在投票激活的那一刻为每个客户端打开 {@link MapVotingScreen}——包括正在地图编辑会话
 * 中的玩家，对他们来说比赛投票是无法行动也绝不应被打断的噪音。所有打开路径都汇聚在 {@code MinecraftClient.setScreen}：
 * 自动打开、投票快捷键与强制转盘画面一视同仁。过滤这一个接缝即可覆盖全部路径，而 {@code setScreen(null)} 的关闭
 * 与其他所有界面原样通过。会话检查包含打开窗口：副本仍在加载时成员资格在服务端已经存在。
 */
@Mixin(value = MinecraftClient.class, priority = 1500)
public abstract class MapVotingScreenEditorFilterMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$hideVoteFromEditors(Screen screen, CallbackInfo ci) {
        if (!(screen instanceof MapVotingScreen)) return;
        if (MapEditClientState.hasSession() || MapEditClientState.opening()) {
            ci.cancel();
        }
    }
}
