package dev.caecorthus.sparkdlc.role.civilian.piggod;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Server-side entry point for Pig God's active skill.
 * 皮革噶的主动技能的服务端入口，只处理该职业自己的金币消耗与状态启动。
 */
public final class PigGodSkillService {
    private PigGodSkillService() {
    }

    public static WitchSkillUseResult use(WitchSkillUseContext context) {
        if (!PigGodRules.isPigGod(context.role())) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.unavailable");
        }
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(context.player());
        if (component.hasActivePigChaseState()) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.pig_chase.active");
        }

        PlayerShopComponent shop = PlayerShopComponent.KEY.get(context.player());
        if (shop.getBalance() < PigGodRules.COIN_COST) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.pig_chase.not_enough_money");
        }
        if (!ensurePsychoHotbarSlot(context.player())) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.pig_chase.no_inventory_space");
        }

        shop.setBalance(shop.getBalance() - PigGodRules.COIN_COST);
        PigGodChaseRuntime.begin(
                context.player(),
                component,
                PigGodRules.FREEZE_TICKS,
                PigGodRules.CHASE_TICKS
        );
        return WitchSkillUseResult.successAfterActiveWindow(
                PigGodRules.COOLDOWN_TICKS,
                "message.sparkdlc.skill.pig_chase.activated"
        );
    }

    /**
     * Prepares a hotbar slot before Wathe's psycho mode inserts its bat.
     * 在调用 Wathe 疯魔前准备快捷栏槽位，避免背包有空位但快捷栏满时启动失败。
     */
    private static boolean ensurePsychoHotbarSlot(ServerPlayerEntity player) {
        int slot = PigGodRules.psychoBatHotbarSlot(hotbarOccupiedSlots(player), player.getInventory().selectedSlot);
        ItemStack displaced = player.getInventory().getStack(slot);
        if (displaced.isEmpty()) {
            return true;
        }

        player.getInventory().setStack(slot, ItemStack.EMPTY);
        player.getInventory().selectedSlot = slot;
        player.dropItem(displaced.copy(), true, false);
        return true;
    }

    private static boolean[] hotbarOccupiedSlots(ServerPlayerEntity player) {
        boolean[] occupiedSlots = new boolean[PigGodRules.HOTBAR_SIZE];
        for (int slot = 0; slot < occupiedSlots.length; slot++) {
            occupiedSlots[slot] = !player.getInventory().getStack(slot).isEmpty();
        }
        return occupiedSlots;
    }
}
