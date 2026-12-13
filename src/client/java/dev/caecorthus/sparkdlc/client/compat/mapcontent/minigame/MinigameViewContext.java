package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

/**
 * The mutable bridge between the screen and the stateless views: the screen's panel metrics, the
 * two selection slots the two-click games use, and the action sink. {@code send} fires a discrete
 * action and blocks until the server acknowledges it; {@code stream} reports a continuous control
 * without blocking. / 屏幕与无状态视图之间的可变桥梁：面板度量、两步点击游戏使用的两个选择槽，
 * 以及操作出口。{@code send} 发出离散操作并在服务端确认前阻断；{@code stream} 以非阻断方式上报
 * 连续控件。
 */
public interface MinigameViewContext {
    /** Selected slot of the two-click interactions, or -1. / 两步点击交互的已选槽位，未选为 -1。 */
    int selected();
    void selected(int value);

    /** Sends a discrete, acknowledged action. / 发送一个需要确认的离散操作。 */
    void send(String action, int first, int second);

    /** Streams a continuous control input; never blocks on the acknowledgement. / 上报连续控件输入；绝不等待确认。 */
    void stream(String action, int first, int second);
}
