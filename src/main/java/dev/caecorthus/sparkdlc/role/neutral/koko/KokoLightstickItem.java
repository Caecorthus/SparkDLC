package dev.caecorthus.sparkdlc.role.neutral.koko;

import java.util.List;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 应援棒 ({@code sparkdlc:koko_lightstick}), sold only in Koko's shop for 200 traffic, {@code maxCount(1)}, hidden
 * when held (NoellesRoles hidden equipment). Single use (owner 2026-12-04): right-click by a living Koko who is not
 * live and not yet cheered consumes it and marks her cheered, which makes her next stream hard (doubled success
 * traffic, a faster minigame with higher goals); the mark is consumed when that stream starts. Nobody else can use it.
 * <p>Client/server authority: both sides apply {@link KokoRules#lightstickUseDenial} to synced state (her role, her
 * owner-synced {@link KokoComponent}), so her client never swings for a use the server refuses; consuming the stack,
 * the mark, the refusal line and the replay entry are server-only.
 * 应援棒（{@code sparkdlc:koko_lightstick}），只在可可的商店出售，售价 200 流量，{@code maxCount(1)}，手持时对他人隐藏
 * （NoellesRoles 隐藏装备）。一次性（所有者 2026-12-04）：未在直播且尚未应援的存活可可右键使用后消耗它并获得应援标记，使她
 * 的下一场直播为困难（成功流量翻倍、小游戏更快且目标更高）；该标记在那场直播开始时消耗。其他人都无法使用。
 * <p>客户端/服务端权威：两端都依据已同步的状态（她的职业、只同步给本人的 {@link KokoComponent}）套用
 * {@link KokoRules#lightstickUseDenial}，因此她的客户端不会为服务端会拒绝的使用挥手；消耗物品、标记、拒绝提示与回放都只在
 * 服务端执行。
 */
public final class KokoLightstickItem extends Item {
    public KokoLightstickItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        String denial = useDenial(user);
        if (denial != null) {
            if (!world.isClient() && user instanceof ServerPlayerEntity player) {
                player.sendMessage(Text.translatable(denial).formatted(Formatting.RED), true);
            }
            return TypedActionResult.fail(stack);
        }
        if (!world.isClient() && user instanceof ServerPlayerEntity player) {
            KokoComponent.KEY.get(player).cheer();
            stack.decrementUnlessCreative(1, player);
            // Only she hears it: the lightstick is hidden equipment. / 只有她听到：应援棒是隐藏装备。
            player.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), SoundCategory.PLAYERS, 0.8F, 1.6F);
            player.sendMessage(Text.translatable("message.sparkdlc.koko.lightstick.cheered")
                    .withColor(KokoRules.COLOR), true);
            KokoReplay.recordLightstick(player);
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    private static @Nullable String useDenial(PlayerEntity user) {
        boolean livingKoko = KokoStreamService.inActiveRound(user) && KokoParticipation.isKoko(user);
        KokoComponent state = KokoComponent.KEY.get(user);
        return KokoRules.lightstickUseDenial(livingKoko, state.isLive(), state.cheered());
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        // Stack data only: the creative search index builds tooltips off-thread with no player.
        // 只读物品堆数据：创造模式搜索索引会在后台线程、无玩家时构建提示文本。
        tooltip.add(Text.translatable("item.sparkdlc.koko_lightstick.tooltip.usage").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.koko_lightstick.tooltip.single_use")
                .formatted(Formatting.DARK_GRAY));
        super.appendTooltip(stack, context, tooltip, type);
    }
}
