package dev.caecorthus.sparkdlc.role.jiahao.corruptcop;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * Bridges NoellesRoles Corrupt Cop server enhancements through public Wathe hooks.
 * 通过 wathe 的公开钩子桥接 NoellesRoles 黑警服务端增强。
 */
public final class CorruptCopFeatureService {
    private static boolean registered;

    private CorruptCopFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        DoorInteraction.EVENT.register(CorruptCopFeatureService::doorInteraction);
    }

    private static DoorInteraction.DoorInteractionResult doorInteraction(
            DoorInteraction.DoorInteractionContext context
    ) {
        PlayerEntity player = context.getPlayer();
        ItemStack handItem = context.getHandItem();
        Item item = handItem.getItem();
        Identifier handItemId = Registries.ITEM.getId(item);
        Role playerRole = GameWorldComponent.KEY.get(context.getWorld()).getRole(player);
        /*
         * The key's effective identity is the real role or the Coroner's borrowed corpse. "Neutral" means
         * neutral-aligned (SparkFactionApi.isNeutralAligned), so the native witch faction and Team Jiahao keep train
         * doors (owner D3).
         * 中立万能钥匙的“有效身份”同时看真实职业和验尸官尸体伪装：
         * 验尸官从中立尸体获得 neutral_master_key 后，应当能按该尸体身份使用列车门能力。
         * “中立”指与中立对齐（SparkFactionApi.isNeutralAligned），原生魔女阵营与嘉豪阵营因此保留列车门能力（所有者 D3）。
         */
        DoorInteraction.DoorInteractionResult result = CorruptCopRules.neutralMasterKeyDoorResult(
                handItemId,
                neutralKeyUser(player, playerRole),
                corruptCopKeyUser(player, playerRole),
                context.getDoorType(),
                context.isBlasted(),
                context.isJammed(),
                context.isOpen(),
                context.requiresKey(),
                player.getItemCooldownManager().isCoolingDown(item)
        );
        if (result == DoorInteraction.DoorInteractionResult.ALLOW) {
            player.getItemCooldownManager().set(item, CorruptCopRules.NEUTRAL_MASTER_KEY_COOLDOWN_TICKS);
        }
        return result;
    }

    /**
     * Whose neutral master key the kit's any-neutral rule serves: a neutral-key role
     * ({@link CorruptCopRules#isNeutralKeyRole}) or a Coroner wearing a corpse that lends the key. Shared with task
     * navigation, which must answer the same doors as this listener. / 本强化的“任意中立”规则服务谁的中立万能钥匙：
     * 中立钥匙身份，或穿着会借出该钥匙的尸体的验尸官。与任务导航共用，导航必须与本监听回答相同的门。
     */
    public static boolean neutralKeyUser(PlayerEntity player, Role playerRole) {
        return CorruptCopRules.isNeutralKeyRole(playerRole, SparkFactionApi::isNeutralAligned)
                || CoronerService.hasNeutralDisguise(player);
    }

    /**
     * Who keeps the Corrupt Cop's key-locked small doors: the Corrupt Cop, or a Coroner wearing his corpse. Shared with
     * task navigation. / 谁拥有黑警的上锁小门：黑警本人，或穿着其尸体的验尸官。与任务导航共用。
     */
    public static boolean corruptCopKeyUser(PlayerEntity player, Role playerRole) {
        return CorruptCopRules.isCorruptCop(playerRole) || CoronerService.hasCorruptCopDisguise(player);
    }
}
