package dev.caecorthus.sparkdlc.navigation;

/**
 * The navigation state its owner sees. Wire contract: {@code TaskNavigationPackets.Snapshot} sends the ordinal as one
 * byte and the client decodes it by position, so constants are only ever appended, never reordered or removed.
 * 导航所有者看到的导航状态。线格式契约：TaskNavigationPackets.Snapshot 以一个字节发送序号，客户端按位置解码，因此常量
 * 只能追加，绝不能重排或删除。
 *
 * <ul>
 * <li>{@code OFF}: navigation is not enabled. / 未启用导航。</li>
 * <li>{@code SEARCHING}: a route is being computed or waits for terrain. / 正在计算路线或等待地形。</li>
 * <li>{@code FOLLOWING}: a route is published and being followed. / 路线已发布并正在跟随。</li>
 * <li>{@code ARRIVED}: the player can operate the target from where they stand. / 玩家在当前位置即可操作目标。</li>
 * <li>{@code PAUSED}: guidance is unavailable for now; the intent is kept. / 暂时无法引导；保留启用意图。</li>
 * <li>{@code NO_ROUTE}: no target is reachable under the player's movement rules. / 在玩家的移动规则下没有可达目标。</li>
 * <li>{@code IDLE}: no unfinished task needs a trip. / 没有需要前往的未完成任务。</li>
 * </ul>
 */
public enum NavigationStatus {
    OFF, SEARCHING, FOLLOWING, ARRIVED, PAUSED, NO_ROUTE, IDLE
}
