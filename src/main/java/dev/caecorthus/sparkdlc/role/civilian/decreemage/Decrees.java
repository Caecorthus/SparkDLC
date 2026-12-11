package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The read side of the Decree Mage's domains, for every feature that a decree forbids something of. It reads only
 * {@link DecreeBoundComponent}, which the server writes and syncs to its owner, so the answer is the same on the server
 * and on the bound player's own client (prediction, key locks, HUD). On a client only the LOCAL player has an answer:
 * every other player reads "not restricted" there. Only living participants of the round are ever bound (a spectator
 * or a dead player is in no domain); ask {@code DecreeDomainService#isRestrictedAt} about a place, such as a corpse.
 * 律令法师领域的读取端，供所有被某条律令禁止了某种行为的功能使用。它只读取由服务端写入并同步给本人的
 * {@link DecreeBoundComponent}，因此服务端与被约束玩家自己的客户端（预测、按键锁、HUD）得到同一答案。客户端上只有本地玩家有答案：
 * 其他玩家在客户端一律读作“未被限制”。只有对局中存活的参与者会被约束（旁观者与死者不在任何领域内）；对某个位置（例如尸体）的判定
 * 请使用 {@code DecreeDomainService#isRestrictedAt}。
 */
public final class Decrees {
    public static final String BLOCKED_KEY = "message.sparkdlc.decree_mage.blocked";
    /** {@link #notifyBlocked} speaks at most once in this many server ticks per player. / {@link #notifyBlocked} 对每名玩家在这么多服务端刻内至多提示一次。 */
    public static final int BLOCKED_NOTICE_GAP_TICKS = 20;
    /** Server thread only: the server tick of each player's last notice. / 仅服务端线程：每名玩家上次提示所在的服务端刻。 */
    private static final Map<UUID, Integer> LAST_NOTICE = new HashMap<>();

    private Decrees() {
    }

    /**
     * Both sides. True while the player is inside a running domain of that decree that binds them (禁止光明 never
     * binds its caster). / 两端通用。玩家身处一个仍在进行、且约束自己的该律令领域内时为 true（“禁止光明”从不约束施法者）。
     */
    public static boolean isRestricted(@Nullable PlayerEntity player, Decree decree) {
        if (player == null) {
            return false;
        }
        List<DecreeDomain> around = DecreeBoundComponent.KEY.get(player).domains();
        if (around.isEmpty()) {
            return false;
        }
        long now = player.getWorld().getTime();
        UUID id = player.getUuid();
        for (DecreeDomain domain : around) {
            if (domain.decree() == decree && domain.runsAt(now) && domain.binds(id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Both sides. Every domain the player stands in, in cast order, a spared caster's own 禁止光明 included (ask
     * {@link DecreeDomain#binds}); immutable. The list may hold a domain whose end tick was just reached: the server
     * drops it at the end of that tick.
     * 两端通用。玩家身处的所有领域，按施放顺序，包括被豁免的施法者自己的“禁止光明”（用 {@link DecreeDomain#binds} 判断）；不可变。
     * 列表中可能含有刚到结束刻的领域：服务端在该刻末移除它。
     */
    public static List<DecreeDomain> domainsAround(@Nullable PlayerEntity player) {
        return player == null ? List.of() : DecreeBoundComponent.KEY.get(player).domains();
    }

    /** Both sides. Whether the player stands in any running domain, binding or not. / 两端通用。玩家是否身处任何仍在进行的领域（无论是否约束自己）。 */
    public static boolean isInAnyDomain(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        long now = player.getWorld().getTime();
        for (DecreeDomain domain : DecreeBoundComponent.KEY.get(player).domains()) {
            if (domain.runsAt(now)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Server only: tells a player on the action bar that a decree refused what they just tried, at most once a second
     * per player, so a hook that refuses every tick (a held key, a held click) may call it freely.
     * 仅服务端：在动作栏告诉玩家刚才的行为被律令拒绝，每名玩家每秒至多一次，因此每刻都会拒绝的钩子（按住的键、按住的点击）可以放心调用。
     */
    public static void notifyBlocked(@Nullable ServerPlayerEntity player) {
        if (player == null || player.getServer() == null) {
            return;
        }
        int now = player.getServer().getTicks();
        Integer last = LAST_NOTICE.get(player.getUuid());
        if (last != null && now - last >= 0 && now - last < BLOCKED_NOTICE_GAP_TICKS) {
            return;
        }
        LAST_NOTICE.put(player.getUuid(), now);
        player.sendMessage(Text.translatable(BLOCKED_KEY).formatted(Formatting.RED), true);
    }

    /** Server only: forgets a player who left. / 仅服务端：忘记已离开的玩家。 */
    static void forgetNotice(UUID playerId) {
        LAST_NOTICE.remove(playerId);
    }

    static void forgetNotices() {
        LAST_NOTICE.clear();
    }
}
