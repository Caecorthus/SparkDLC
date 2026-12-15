package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * Which screens the self-select opening leaves alone because the player went there from the game menu, and the
 * decision whether the opening covers the screen now shown. Pure (screens are only compared by identity, no client
 * class is named), so the game tests run it on the server.
 * <p>
 * The path starts with the game menu the player opened with Esc. A screen joins it only when it is what is on screen
 * right after a screen of the path handled a click or a key ({@link #went}): the options and everything under them,
 * also another mod's settings, whatever their classes are. A screen that appears any other way is not on the path,
 * so a sign editor or a book the server opens over the menu is covered like anywhere else. The path is forgotten as
 * soon as the player is out of it (no screen, the opening itself, or a screen that was covered).
 * <p>
 * 自选开局界面因“玩家是从游戏菜单进去的”而不去盖住哪些界面，以及是否盖住当前界面的判定。纯逻辑（界面只按同一性比较，不涉及任何
 * 客户端类），游戏测试可在服务端运行。这条路径从玩家按 Esc 打开的游戏菜单开始；只有当路径上的某个界面处理完一次点击或按键之后屏幕上
 * 换成了另一个界面时，后者才加入路径（{@link #went}）：选项及其下的一切，也包括其他模组的设置界面，不论其类是什么。以其他方式出现的
 * 界面不在路径上，因此服务端在菜单之上打开的告示牌编辑界面或书本会像平时一样被盖住。玩家一离开这条路径（没有界面、回到开局界面本身、
 * 或某个界面被盖住），路径即被遗忘。
 */
public final class SelfSelectMenuPath {
    /** What the watcher finds on screen. / 监视逻辑在屏幕上看到的内容。 */
    public enum Shown {
        /** No screen: the player is back in the game. / 没有界面：玩家回到了游戏中。 */
        NOTHING,
        /** The opening screen itself. / 开局界面本身。 */
        OPENING,
        /**
         * A vanilla screen the opening never replaces: death, terrain loading, a confirmation (the server's resource
         * pack prompt, a link), a disconnect or progress message.
         * 开局界面绝不替换的原版界面：死亡、地形加载、确认（服务端资源包提示、链接）、断开连接或进度提示。
         */
        PROTECTED,
        /** A container, which only the server opens. / 容器界面，只会由服务端打开。 */
        CONTAINER,
        /** Any other screen. / 其他任何界面。 */
        OTHER
    }

    private final Set<Object> screens = Collections.newSetFromMap(new IdentityHashMap<>());

    /** The player opened the game menu {@code menu} from the opening. / 玩家从开局界面打开了游戏菜单 {@code menu}。 */
    public void open(Object menu) {
        screens.clear();
        screens.add(menu);
    }

    /**
     * {@code from} has just handled an input of the player and {@code to} is on screen now. Returns whether
     * {@code to} joined the path by this (the caller then listens to its inputs too): only when {@code from} is on
     * the path and {@code to} is another screen that was not.
     * {@code from} 刚处理完玩家的一次输入，此刻屏幕上是 {@code to}。返回 {@code to} 是否因此加入路径（调用方随后也要监听它的输入）：
     * 仅当 {@code from} 在路径上、且 {@code to} 是此前不在路径上的另一个界面时。
     */
    public boolean went(Object from, @Nullable Object to) {
        return to != null && to != from && screens.contains(from) && screens.add(to);
    }

    /** Whether {@code screen} is on the path. / {@code screen} 是否在路径上。 */
    public boolean holds(@Nullable Object screen) {
        return screen != null && screens.contains(screen);
    }

    /** The player is out of the menu. / 玩家已离开菜单。 */
    public void leave() {
        screens.clear();
    }

    /**
     * Whether the opening is to be put over {@code screen}, of kind {@code shown}; forgets the path when the player
     * is out of it. Never over the opening itself or a protected screen (the path is kept under a protected one: a
     * prompt that is answered returns to the menu it came over); not over a screen of the path, a container
     * excepted; over everything else.
     * 是否要用开局界面盖住类型为 {@code shown} 的 {@code screen}；玩家离开路径时遗忘路径。开局界面本身与受保护的界面绝不盖（受保护
     * 界面之下的路径保留：提示被回应后会回到它盖住的菜单）；路径上的界面不盖，容器除外；其余一律盖住。
     */
    public boolean covers(@Nullable Object screen, Shown shown) {
        if (shown == Shown.PROTECTED) {
            return false;
        }
        if (shown == Shown.OPENING) {
            leave();
            return false;
        }
        if (shown == Shown.OTHER && holds(screen)) {
            return false;
        }
        leave();
        return true;
    }
}
