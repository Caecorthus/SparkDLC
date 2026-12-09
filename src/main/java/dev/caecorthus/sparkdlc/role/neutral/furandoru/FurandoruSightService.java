/*
 * Derived from StarRailExpress THRedHouseRoles (setCanUseInstinctAndNightVision, setCanIgnoreBlackout) and
 * RoleInstinctRegister at commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see
 * THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.doctor4t.wathe.api.event.BlackoutEffect;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * What the Devil's Sister sees (StarRailExpress gives the role instinct with night vision and lets it ignore
 * blackouts). Her instinct: while she holds the instinct key, every other player who is not spectating shows in
 * {@link FurandoruRules#INSTINCT_COLOR}, the Lone Walker's kind of rule (a keyed result needs no killer rights; the
 * policy list is asked on the client and reads synced state only). A blackout: Wathe blinds everyone who is not a
 * killer unless a {@code BlackoutEffect.BEFORE} listener answers; hers takes the Blindness away and gives Night Vision
 * for the blackout, as Wathe gives its killers. The light her instinct key adds in the dark is the client's
 * ({@link FurandoruRules#usesKillerStyleInstinctLight}); being hidden from the killers' instinct (passive 3) is the
 * client's too.
 * 恶魔之妹看到的东西（StarRailExpress 给了这个职业带夜视的直觉，并让它无视停电）。她的直觉：按住直觉键时，其他每名非旁观玩家都以
 * {@link FurandoruRules#INSTINCT_COLOR} 显示，与孤行者同类的规则（需按键的结果不要求杀手权限；策略列表在客户端询问，只读取已同步的
 * 状态）。停电：Wathe 会让所有非杀手失明，除非有 {@code BlackoutEffect.BEFORE} 监听器应答；她的监听器去掉失明，并在停电期间给予
 * 夜视，与 Wathe 给杀手的一样。直觉键在黑暗中带来的亮度属于客户端（{@link FurandoruRules#usesKillerStyleInstinctLight}）；不被杀手
 * 直觉看到（被动 3）同样属于客户端。
 */
public final class FurandoruSightService {
    private static boolean registered;

    private FurandoruSightService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SparkFactionApi.registerInstinctPolicy(FurandoruSightService::instinct);
        BlackoutEffect.BEFORE.register(FurandoruSightService::beforeBlackoutEffect);
    }

    private static FactionInstinctPolicy.@Nullable InstinctResult instinct(PlayerEntity viewer, Entity target,
                                                                         GameWorldComponent game) {
        if (viewer == target || !(target instanceof PlayerEntity player)
                || GameFunctions.isPlayerSpectatingOrCreative(player)
                || !FurandoruRules.isFurandoru(game.getRole(viewer))) {
            return null;
        }
        return FactionInstinctPolicy.InstinctResult.show(FurandoruRules.INSTINCT_COLOR, true,
                FurandoruRules.INSTINCT_PRIORITY);
    }

    static BlackoutEffect.@Nullable BlackoutResult beforeBlackoutEffect(ServerPlayerEntity player, int durationTicks) {
        if (!FurandoruRules.isFurandoru(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return null;
        }
        player.removeStatusEffect(StatusEffects.BLINDNESS);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, durationTicks, 0,
                false, false, true));
        return BlackoutEffect.BlackoutResult.cancel();
    }
}
