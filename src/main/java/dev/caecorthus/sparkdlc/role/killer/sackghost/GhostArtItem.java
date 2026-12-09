package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * A ghost art (诡物, {@code sparkdlc:ghost_art_<id>}): one class for the eight items, each carrying its
 * {@link GhostArt}. The Sack Ghost draws them with its ability key, but an art is an item of no role (iron rule "items
 * are never bound to a role"): whoever holds it casts it on right click, and nothing here or in the cast reads the
 * holder's role, faction or stage. Targets are chosen by {@link SackGhostTargets#artTarget}.
 * 诡物（{@code sparkdlc:ghost_art_<id>}）：八件物品共用一个类，各自带有其 {@link GhostArt}。布袋鬼用技能键抽取它们，但诡物不属于
 * 任何职业（铁令“物品永远不绑定角色”）：任何持有者右键即可施放，这里与施放过程都不读取持有者的职业、阵营或阶段。目标由
 * {@link SackGhostTargets#artTarget} 决定。
 */
public final class GhostArtItem extends Item {
    private final GhostArt art;

    public GhostArtItem(GhostArt art, Settings settings) {
        super(settings);
        this.art = art;
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    public GhostArt art() {
        return art;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        // arts stream: cast the art (server side), then the vanilla item cooldown
        // (SackGhostRules.artCooldownTicks(art)) and the 50 % consumption (SackGhostRules.consumesOnCast).
        // 诡物部分：在服务端施放诡物，然后开始原版物品冷却并按 50% 概率消耗。
        return TypedActionResult.pass(user.getStackInHand(hand));
    }
}
