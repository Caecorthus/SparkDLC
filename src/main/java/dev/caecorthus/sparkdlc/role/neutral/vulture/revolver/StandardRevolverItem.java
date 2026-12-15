package dev.caecorthus.sparkdlc.role.neutral.vulture.revolver;

import dev.doctor4t.wathe.item.RevolverItem;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Standard Revolver ({@code sparkdlc:standard_revolver}, 制式左轮): Wathe's own revolver (it extends
 * {@link RevolverItem}, sits in {@code wathe:guns} and {@code sparkdlc:pistols}, and fires through Wathe's
 * {@code wathe:gunshoot} receiver with Wathe's 30-block aim, 10 s cooldown and kill,
 * {@code mixin.role.neutral.vulture.GunShootPayloadStandardRevolverMixin}), except that each shot spends one loaded
 * round and that it never drops (owner 2026-12-14): no innocent-shot punishment, no drop on death. The rounds are a
 * count in CUSTOM_DATA ({@code StandardRevolverRounds}, the Sniper M1903A4's
 * {@code LoadedRounds} model), filled one at a time by the Vulture's shop.
 * <p>Empty: pulling the trigger sends nothing; the shooter's own client plays a dry click and shows an action-bar hint
 * (no shot, no cooldown). The server refuses a {@code wathe:gunshoot} for an empty one as well. Whoever holds it can
 * use it (the mod's any-holder rule); only the Vulture's shop loads it.</p>
 * 制式左轮（{@code sparkdlc:standard_revolver}）：就是 Wathe 自己的左轮（继承 {@link RevolverItem}，位于 {@code wathe:guns} 与
 * {@code sparkdlc:pistols}，经 Wathe 的 {@code wathe:gunshoot} 接收器开火，沿用 Wathe 的 30 格瞄准、10 秒冷却与击杀，见
 * {@code mixin.role.neutral.vulture.GunShootPayloadStandardRevolverMixin}），只是每次射击消耗一发已装填的子弹，而且它永不掉落
 * （所有者 2026-12-14）：没有误伤好人的惩罚，死亡时也不掉落。子弹是
 * CUSTOM_DATA 中的计数（{@code StandardRevolverRounds}，沿用狙击手 M1903A4 的 {@code LoadedRounds} 模式），由秃鹫的商店
 * 逐发装填。
 * <p>空枪：扣扳机不发送任何内容；射手自己的客户端播放空响并在动作栏提示（不开火、不进冷却）。服务端同样拒绝空枪的
 * {@code wathe:gunshoot}。谁持有谁就能用（本模组的“谁拿谁能用”规则）；只有秃鹫的商店能装填它。</p>
 */
public final class StandardRevolverItem extends RevolverItem {
    public static final String NO_ROUNDS_KEY = "message.sparkdlc.standard_revolver.no_rounds";
    private static final String ROUNDS_KEY = "StandardRevolverRounds";

    public StandardRevolverItem(Settings settings) {
        super(settings);
    }

    public static Item.Settings createSettings() {
        return new Item.Settings().maxCount(1);
    }

    public static boolean isStandardRevolver(ItemStack stack) {
        return stack.getItem() instanceof StandardRevolverItem;
    }

    /** Loaded rounds of a Standard Revolver stack (0 for anything else). / 制式左轮物品堆的已装填子弹（其他物品为 0）。 */
    public static int rounds(ItemStack stack) {
        if (!isStandardRevolver(stack)) {
            return 0;
        }
        NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
        return customData == null ? 0 : StandardRevolverRules.clamp(customData.copyNbt().getInt(ROUNDS_KEY));
    }

    /** Server: writes the loaded rounds (0 removes the key). / 服务端：写入已装填子弹（为 0 时移除该键）。 */
    static void setRounds(ItemStack stack, int rounds) {
        NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
        NbtCompound nbt = customData == null ? new NbtCompound() : customData.copyNbt();
        int clamped = StandardRevolverRules.clamp(rounds);
        if (clamped > 0) {
            nbt.putInt(ROUNDS_KEY, clamped);
        } else {
            nbt.remove(ROUNDS_KEY);
        }
        if (nbt.isEmpty()) {
            stack.remove(DataComponentTypes.CUSTOM_DATA);
        } else {
            stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
        }
    }

    /**
     * A loaded gun is Wathe's revolver ({@code super.use}: the client aims and sends {@code wathe:gunshoot}). An empty
     * one fails: its holder's client plays the dry click and the hint, the server does nothing.
     * 装了子弹的枪就是 Wathe 的左轮（{@code super.use}：客户端瞄准并发送 {@code wathe:gunshoot}）。空枪返回失败：持有者的客户端
     * 播放空响并提示，服务端什么都不做。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (StandardRevolverRules.fires(rounds(stack))) {
            return super.use(world, user, hand);
        }
        if (world.isClient) {
            user.playSound(SoundEvents.BLOCK_DISPENSER_FAIL, 0.8F, 1.4F);
            user.sendMessage(Text.translatable(NO_ROUNDS_KEY).formatted(Formatting.RED), true);
        }
        return TypedActionResult.fail(stack);
    }

    /**
     * Fabric seam: a shot or a load only rewrites CUSTOM_DATA, so the held gun never replays the equip animation.
     * Fabric 接缝：射击与装填只改写 CUSTOM_DATA，因此手持的枪不会重播换手动画。
     */
    @Override
    public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack,
                                                  ItemStack newStack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.standard_revolver.tooltip.rounds", rounds(stack),
                        StandardRevolverRules.MAX_ROUNDS)
                .formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.standard_revolver.tooltip").formatted(Formatting.GRAY));
        super.appendTooltip(stack, context, tooltip, type);
    }
}
