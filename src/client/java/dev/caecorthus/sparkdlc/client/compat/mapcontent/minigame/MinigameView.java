package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/**
 * The client face of one minigame kind: it draws the server-snapshotted state inside the 360x236
 * panel, translates clicks and keys into actions, and polls continuous controls once per client
 * tick. Views are stateless static dispatchers; any view-owned selection lives on the screen and is
 * passed through {@link MinigameViewContext}. Everything the round decides — legality, completion,
 * failure — stays on the server; the view only ever renders and reports inputs.
 * 一种小游戏的客户端外观：在 360x236 面板内绘制服务端快照状态，把点击与按键翻译成操作，并在每个
 * 客户端刻轮询一次连续控件。视图是无状态静态分发；视图自有的选择态存放在屏幕上，经
 * {@link MinigameViewContext} 传入。局面的一切裁决——合法、完成、失败——都在服务端；视图只负责
 * 渲染与上报输入。
 */
public interface MinigameView {
    /** Draws the play area; {@code x,y} is the panel origin, {@code ly} the content top below the title. / 绘制游玩区；{@code x,y} 为面板原点，{@code ly} 为标题之下内容顶边。 */
    void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound state, int x, int y, int mx, int my, float delta);

    /** Handles a click; returns true when it meant something to the game. / 处理一次点击；对游戏有意义时返回真。 */
    default boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) { return false; }

    /** Handles a key press; returns true when consumed. / 处理一次按键；被消费时返回真。 */
    default boolean keyPressed(MinigameViewContext ctx, NbtCompound state, int key) { return false; }

    /** Handles a key release. / 处理一次按键松开。 */
    default void keyReleased(MinigameViewContext ctx, NbtCompound state, int key) { }

    /** Polls continuous controls once per client tick. / 每个客户端刻轮询一次连续控件。 */
    default void tick(MinigameViewContext ctx, NbtCompound state) { }

    /** Draws a hint line; the default uses the per-kind {@code hint.<type>} lang key. / 绘制提示行；默认使用按种类的 {@code hint.<type>} 语言键。 */
    default void hint(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound state, int x, int y) {
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.hint." + state.getString("type")), x + 180, y + 192, 0xFFBBBBBB);
    }

    /** The shared accent palette of the original three games, reused across the new kinds. / 原三种共用的强调色板，新种类沿用。 */
    static int color(int i) {
        return new int[]{0xFFE45D58, 0xFF5D8FE4, 0xFF71BB76, 0xFFE5C65C, 0xFFAA77DD, 0xFF66CCCC, 0xFFE08858, 0xFF9DA7B0}[Math.floorMod(i, 8)];
    }
}
