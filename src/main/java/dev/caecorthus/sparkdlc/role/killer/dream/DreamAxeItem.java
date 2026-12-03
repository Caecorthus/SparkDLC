package dev.caecorthus.sparkdlc.role.killer.dream;

import dev.caecorthus.sparkdlc.util.ChargedMeleeFeedback;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ToolMaterials;
import net.minecraft.server.network.ServerPlayerEntity;

public final class DreamAxeItem extends AxeItem {
    public DreamAxeItem() {
        super(ToolMaterials.IRON, new Item.Settings().maxCount(1)
                .attributeModifiers(AxeItem.createAttributeModifiers(ToolMaterials.IRON, 5, -3.0F)));
    }

    static void attack(PlayerEntity user, PlayerEntity target) {
        // No role read on the swing (items are never role-bound); DreamRole.axeHit keeps the server-side rules.
        // 挥击不读取职业（物品永不绑定职业）；服务端规则仍由 DreamRole.axeHit 判定。
        if (GameWorldComponent.KEY.get(user.getWorld()).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !GameFunctions.isPlayerPlayingAndAlive(user) || user.isSpectator()
                || user.getItemCooldownManager().isCoolingDown(user.getMainHandStack().getItem())) return;
        // The callback consumes vanilla's attack, so recharge needs the swing on both sides.
        // 回调接管了原版攻击，客户端和服务端都需要为这次挥击重置蓄力。
        boolean charged = user.getAttackCooldownProgress(0.5F) >= 1.0F;
        user.resetLastAttackedTicks();
        if (charged && user instanceof ServerPlayerEntity attacker && target instanceof ServerPlayerEntity victim
                && DreamRole.axeHit(attacker, victim)) {
            ChargedMeleeFeedback.play(attacker, victim, false);
        }
    }
}
