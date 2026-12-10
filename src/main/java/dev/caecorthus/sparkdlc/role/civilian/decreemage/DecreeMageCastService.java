/*
 * Derived from StarRailExpress DecreeMageRole (cast) at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

/**
 * Issues a decree (颁布律令): the server's answer to {@code sparkdlc:decree_cast}. Opening the word list costs
 * nothing and asks the server nothing; only a confirmed word arrives here, and only a request that passes
 * {@link DecreeMageRules#verdict} takes the decree's coins, marks it used for the round, starts the 65 s cooldown
 * (counted from the cast), writes the replay line and opens the domain ({@link DecreeDomainService#cast}).
 * 颁布律令：服务端对 {@code sparkdlc:decree_cast} 的应答。打开词库不花费任何东西，也不询问服务端；只有被确认的词语会到达这里，并且只有
 * 通过 {@link DecreeMageRules#verdict} 的请求才会扣除该律令的金币、记为本局已用、开始 65 秒冷却（自施放起算）、写入回放并展开领域
 * （{@link DecreeDomainService#cast}）。
 */
public final class DecreeMageCastService {
    public static final String COOLDOWN_KEY = "message.sparkdlc.decree_mage.cooldown";
    public static final String INVALID_KEY = "message.sparkdlc.decree_mage.invalid";
    public static final String USED_KEY = "message.sparkdlc.decree_mage.used";
    public static final String FUNDS_KEY = "message.sparkdlc.decree_mage.funds";
    /**
     * "现在无法颁布律令。" The server stays silent on a locked request (as every role skill does); the line is for
     * the list screen, which knows the same locks from synced state.
     * “现在无法颁布律令。”服务端对被锁住的请求保持沉默（与所有职业技能一致）；该文案供词库界面使用，界面可从已同步状态得知同样的锁。
     */
    public static final String UNAVAILABLE_KEY = "message.sparkdlc.decree_mage.unavailable";

    private DecreeMageCastService() {
    }

    /**
     * Called on the server thread for every request. The safe-time, stun, daze, session, duel and Fear payload guards
     * already drop most refused requests; this re-checks every gate against server state, so the client can only ask.
     * 每个请求都在服务端线程调用。安全时间、眩晕、饕餮眩晕、各类会话、决斗与恐惧的数据包拦截已丢弃大多数被拒请求；此处按服务端状态
     * 重新检查每个门槛，客户端只能“请求”。
     */
    public static void tryCast(@Nullable ServerPlayerEntity player, @Nullable String decreeId) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        DecreeMageComponent state = DecreeMageComponent.KEY.get(player);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        Decree decree = Decree.byId(decreeId);
        int cooldown = state.cooldownRemaining(now);
        DecreeMageRules.Verdict verdict = DecreeMageRules.verdict(
                DecreeMageRules.isDecreeMage(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player),
                ControlExpertStun.isStunned(player),
                // Includes a 禁止释放技能 domain around the mage, its own too (the hub's role-skill block).
                // 包括法师周围的“禁止释放技能”领域，自己的也算（注册中心登记的职业技能封锁）。
                SparkTraitsApi.isRoleSkillBlocked(player),
                cooldown <= 0,
                GrandWitchFearService.isPlayerFeared(player),
                decree != null,
                decree != null && !state.isUsed(decree),
                decree != null && shop.getBalance() >= decree.cost());
        switch (verdict) {
            case CAST -> cast(player, shop, state, decree, now);
            case COOLING_DOWN -> refuse(player, Text.translatable(COOLDOWN_KEY, TickTime.ceilSeconds(cooldown)));
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case UNKNOWN_DECREE -> refuse(player, Text.translatable(INVALID_KEY));
            case ALREADY_USED -> refuse(player, Text.translatable(USED_KEY));
            case NO_COINS -> refuse(player, Text.translatable(FUNDS_KEY));
            case REFUSE -> {
            }
        }
    }

    private static void refuse(ServerPlayerEntity player, Text message) {
        player.sendMessage(message.copy().formatted(Formatting.RED), true);
    }

    private static void cast(ServerPlayerEntity player, PlayerShopComponent shop, DecreeMageComponent state,
                             Decree decree, long now) {
        // addToBalance with a negative amount, the house way for skill costs. / 以负数调用 addToBalance，与其他技能扣费方式相同。
        shop.addToBalance(-decree.cost());
        state.markUsed(decree);
        state.setReadyTick(now + DecreeMageRules.CAST_COOLDOWN_TICKS);
        DecreeMageReplay.recordCast(player, decree);
        DecreeDomainService.cast(player, decree);
    }
}
