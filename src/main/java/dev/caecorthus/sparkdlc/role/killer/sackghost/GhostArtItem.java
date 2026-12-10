package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtCasting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * A ghost art (诡物, {@code sparkdlc:ghost_art_<id>}): one class for the eight items, each carrying its
 * {@link GhostArt}. The Sack Ghost draws them with its ability key, but an art is an item of no role (iron rule "items
 * are never bound to a role"): whoever holds it casts it on right click, and nothing here or in the cast reads the
 * holder's role, faction or stage. Targets are chosen by {@link SackGhostTargets#artTarget}.
 * 诡物（{@code sparkdlc:ghost_art_<id>}）：八件物品共用一个类，各自带有其 {@link GhostArt}。布袋鬼用技能键抽取它们，但诡物不属于
 * 任何职业（铁令“物品永远不绑定角色”）：任何持有者右键即可施放，这里与施放过程都不读取持有者的职业、阵营或阶段。目标由
 * {@link SackGhostTargets#artTarget} 决定。
 *
 * <p>Every right click ends in {@link #use}: in the air through vanilla, on a block or an entity because
 * {@code art.GhostArtFeature} forwards those clicks to the item-use flow before the block or entity sees them (the
 * art wins over a door or a seat, as in StarRailExpress). The server casts ({@link GhostArtCasting#cast}); the client
 * only answers "used" so the click is sent. The item guards ({@code art.GhostArtGuards}) read the item alone.
 * 每次右键最终都进入 {@link #use}：对空气由原版进入；对方块或实体则由 {@code art.GhostArtFeature} 在方块或实体处理之前把点击转入
 * 物品使用流程（诡物优先于门与座椅，与 StarRailExpress 相同）。服务端施放（{@link GhostArtCasting#cast}）；客户端只回答“已使用”以便
 * 发送点击。物品防护（{@code art.GhostArtGuards}）只看物品本身。</p>
 */
public final class GhostArtItem extends Item {
    /** The line every art's tooltip ends with. / 每件诡物提示末尾共用的一行。 */
    public static final String SHARED_TOOLTIP_KEY = "item.sparkdlc.ghost_art.note";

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
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient()) {
            return TypedActionResult.success(stack, true);
        }
        if (user instanceof ServerPlayerEntity holder && GhostArtCasting.cast(holder, stack, art)) {
            // A consumed art left the hand: answer with what is there now. / 被消耗的诡物已离手：返回手中现有的物品。
            return TypedActionResult.consume(user.getStackInHand(hand));
        }
        return TypedActionResult.fail(stack);
    }

    /**
     * Reached only when nothing forwarded the click (see the class note): the same cast.
     * 仅在点击未被转发时到达（见类说明）：同一次施放。
     */
    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        return player == null ? ActionResult.PASS : use(context.getWorld(), player, context.getHand()).getResult();
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        return use(user.getWorld(), user, hand).getResult();
    }

    /** Never inside a bundle or a shulker box. / 永远不能放进收纳袋或潜影盒。 */
    @Override
    public boolean canBeNested() {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable(getTranslationKey() + ".desc").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable(SHARED_TOOLTIP_KEY).formatted(Formatting.DARK_PURPLE));
    }
}
