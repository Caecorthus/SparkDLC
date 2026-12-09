/*
 * Derived from StarRailExpress InstinctManager (furandoruSafeLine in the killers' default instinct) at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.client.instinct.InstinctViewer;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.function.IntSupplier;

/**
 * Client only. The Devil's Sister's passive 3 (rule in {@link FurandoruInstinctRules#cloaks}), driven by
 * {@code FurandoruInstinctCloakMixin} and written like the USEC's scoped cloak: Wathe's whole
 * {@code getInstinctHighlight} for a cloaked sister runs as a "cloaked evaluation" in which Wathe's two keyed instinct
 * gates, {@code isInstinctEnabled()} and {@code isInstinctEnabledAndIsKiller()}, read false. That is exactly "this
 * killer is not holding the instinct key, for this target only": Wathe's killer default, a keybind event result and
 * every HEAD answer, RETURN fallback and listener that keys on those gates fall to -1, while highlights that need no
 * key ({@code always} results: Remilia's 5-block sight, marks, Moments, the Final Moment) are untouched, and so is
 * vanilla Glowing (her passive 2), which never asks this method. Returning -1 outright would wipe those too.
 * Presentation only: nothing is sent. The evaluation depth is per thread, so a nested evaluation (a Magician puppet
 * asks again for its copied player) restores correctly.
 * 仅客户端。恶魔之妹的被动 3（规则见 {@link FurandoruInstinctRules#cloaks}），由 {@code FurandoruInstinctCloakMixin} 驱动，写法
 * 与 USEC 的开镜隐蔽相同：对被隐蔽的恶魔之妹，Wathe 的整个 {@code getInstinctHighlight} 以“隐蔽求值”运行，其间 Wathe 的两个按键
 * 本能入口 {@code isInstinctEnabled()} 与 {@code isInstinctEnabledAndIsKiller()} 读为 false。这正是“仅对该目标而言，这名杀手
 * 没有按住本能键”：Wathe 的杀手默认逻辑、需按键的事件结果，以及所有依这两个入口作答的 HEAD 结果、RETURN 兜底与监听器都落为 -1；
 * 无需按键的高亮（{@code always} 结果：蕾米莉亚的 5 格视野、各种标记与时刻、终局时刻）不受影响，原版发光（她的被动 2）也不受影响，
 * 因为它从不询问这个方法。直接返回 -1 会把这些也一并抹掉。仅为显示，不发送任何数据。求值深度按线程记录，因此嵌套求值（魔术师皮套
 * 为其复制的玩家再次询问）能正确恢复。
 */
public final class FurandoruInstinctCloak {
    private static final ThreadLocal<int[]> CLOAKED_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private FurandoruInstinctCloak() {
    }

    /**
     * Runs {@code evaluation} inside a cloaked evaluation; nests and always restores.
     * 在隐蔽求值内执行 {@code evaluation}；可嵌套且总会恢复。
     */
    public static int evaluateCloaked(IntSupplier evaluation) {
        int[] depth = CLOAKED_DEPTH.get();
        depth[0]++;
        try {
            return evaluation.getAsInt();
        } finally {
            depth[0]--;
        }
    }

    /** Whether this thread is inside a cloaked evaluation. / 当前线程是否处于隐蔽求值内。 */
    public static boolean inCloakedEvaluation() {
        return CLOAKED_DEPTH.get()[0] > 0;
    }

    /**
     * Whether the local viewer's keyed instinct must not show {@code target} right now. Cheapest test first: almost no
     * entity is a Devil's Sister, so every other round and every other target leave at the role read.
     * 本地观察者的按键本能此刻是否不得显示 {@code target}。最便宜的判断在前：几乎没有实体是恶魔之妹，因此其他对局、其他目标都在
     * 读取职业处返回。
     */
    public static boolean cloaks(Entity target) {
        if (!(target instanceof PlayerEntity player)
                || !FurandoruRules.isFurandoru(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return false;
        }
        InstinctViewer viewer = InstinctViewer.current();
        if (viewer == null || viewer.player() == player) {
            return false;
        }
        Role viewerRole = viewer.role();
        return FurandoruInstinctRules.cloaks(
                SparkDlcServerConnection.isConfirmedServer(),
                viewer.playingAndAlive() && !GameFunctions.isPlayerSpectatingOrCreative(viewer.player()),
                viewerRole != null && viewerRole.canUseKiller() || viewer.effectiveKiller(),
                GameTimeComponent.KEY.get(player.getWorld()).getTime());
    }
}
