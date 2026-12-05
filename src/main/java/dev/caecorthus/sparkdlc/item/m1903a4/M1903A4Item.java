package dev.caecorthus.sparkdlc.item.m1903a4;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.StackReference;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ClickType;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Sniper's M1903A4. Holding use only raises the rifle to its scope (owner 2026-12-05; until then it was a bow
 * whose release fired): nothing is spent, no gate is asked, and it works with an empty rifle and during every
 * cooldown, like the AXMC. Firing is the {@code sparkdlc:fire_m1903a4} C2S intent the client sends on the attack key,
 * from the hip or raised, validated and resolved by {@link M1903A4FireService} through the {@link M1903A4Combat#decide}
 * gate (a refused shot spends nothing). The item stays a {@code BowItem}, so other players see the two-armed aiming
 * pose while it is raised and its model keeps the {@code item/bow} parent. It loads .30-06 rounds into a five-slot
 * stack the way the Hunter's double barrel loads shells: each right-click with the ammunition (or an inventory
 * right-click on the rifle) pushes one round, the last loaded is fired first. Loading and firing are
 * server-authoritative, from the main hand only.
 * <p>
 * Cooldown contract: every write goes through {@link M1903A4Cooldowns} ("max + exact" on the holder's cooldown
 * manager, never shortening a longer lock): 60 s at round start, 10 s after a shot, and a 2 s floor after a load.
 * 狙击手的 M1903A4。按住使用键只会把步枪举到瞄准镜前（所有者 2026-12-05；此前它是一把松手即开火的弓）：不消耗任何东西、
 * 不询问任何门槛，空枪与所有冷却期间都能举起，与 AXMC 相同。开火是客户端按下攻击键时发送的 {@code sparkdlc:fire_m1903a4}
 * C2S 意图，腰射或举镜均可，由 {@link M1903A4FireService} 经 {@link M1903A4Combat#decide} 门槛校验并结算（被拒绝的射击
 * 不消耗任何东西）。物品仍是 {@code BowItem}，因此举镜时其他玩家看到双臂瞄准姿势，模型也保留 {@code item/bow} 父模型。
 * 它按猎人双管猎枪的方式把 .30-06 子弹压进五格弹栈：用弹药右键一次（或在背包中右键步枪）装入一发，后装先打。装填与开火
 * 均为服务端权威，只限主手。
 * <p>
 * 冷却契约：所有写入都经过 {@link M1903A4Cooldowns}（在持有者的冷却管理器上“取大 + 精确”，绝不缩短更长的锁定）：开局 60 秒、
 * 开火后 10 秒、装填后 2 秒下限。
 */
public class M1903A4Item extends BowItem {
    public static final int MAX_ROUNDS = 5;
    /** Muzzle point: this far along the look vector, this far below eye level. / 枪口：沿视线的距离与低于眼睛的高度。 */
    private static final double MUZZLE_DISTANCE = 0.95D;
    private static final double MUZZLE_DROP = 0.12D;

    private static final String LOADED_ROUNDS_KEY = "LoadedRounds";

    public M1903A4Item(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    /**
     * Holding use only raises the rifle to its scope; nothing else happens on either side, and no fire gate is asked:
     * an empty rifle and a rifle on any of its cooldowns raise as well (the server reaches this method during a
     * cooldown through {@code ServerPlayerInteractionManagerUsecScopeMixin}). Main hand only: an off-hand rifle passes,
     * so a failed main-hand ammo load never falls through into raising the off-hand rifle, and only the main hand
     * fires. BowItem.use refuses without arrows in the inventory; the rifle needs none.
     * 按住使用键只会把步枪举到瞄准镜前；两端都不做其他事，也不询问开火门槛：空枪与处于任何冷却中的步枪同样可以举起（冷却期间
     * 服务端经 {@code ServerPlayerInteractionManagerUsecScopeMixin} 到达本方法）。只限主手：副手步枪返回 PASS，因此主手
     * 弹药装填失败时不会转而举起副手步枪，而且只有主手能开火。原版 BowItem.use 会因为背包里没有箭而拒绝；步枪不需要箭。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (hand != Hand.MAIN_HAND) {
            return TypedActionResult.pass(stack);
        }
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    /**
     * Lowering the scope does nothing at all: no round, no cooldown, no sound (owner 2026-12-05; until then any release
     * fired). It deliberately does not call {@code super}: {@code BowItem} would loose an arrow for a creative holder.
     * The shot is {@link M1903A4FireService#fire}.
     * 放下瞄准镜什么也不做：不耗弹、不进入冷却、不出声（所有者 2026-12-05；此前任何松手都会开火）。刻意不调用 {@code super}：
     * {@code BowItem} 会让创造模式的持有者射出一支箭。射击见 {@link M1903A4FireService#fire}。
     */
    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
    }

    /**
     * Left-click fires, so the held rifle never breaks blocks (owner 2026-12-05), like the AXMC and the M32A1.
     * 左键用于开火，因此手持步枪永不破坏方块（所有者 2026-12-05），与 AXMC、M32A1 相同。
     */
    @Override
    public boolean canMine(BlockState state, World world, BlockPos pos, PlayerEntity miner) {
        return false;
    }

    /**
     * Fabric seam: loading and firing only rewrite CUSTOM_DATA, so the held rifle never replays the equip animation.
     * Fabric 接缝：装填与开火只改写 CUSTOM_DATA，因此手持步枪不会重播换手动画。
     */
    @Override
    public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack,
                                                  ItemStack newStack) {
        return false;
    }

    /** Muzzle point: eye level, a little below the look vector and a hair to the right/left of centre.
     *  枪口位置：眼睛高度、沿视线前方、略微偏低。 */
    public static Vec3d muzzle(ServerPlayerEntity shooter) {
        Vec3d look = shooter.getRotationVec(1.0F);
        return new Vec3d(
                shooter.getX() + look.x * MUZZLE_DISTANCE,
                shooter.getEyeY() - MUZZLE_DROP + look.y * MUZZLE_DISTANCE,
                shooter.getZ() + look.z * MUZZLE_DISTANCE
        );
    }

    /**
     * One round leaves the top of the stack. Package-private for {@link M1903A4FireService}, the only caller.
     * 弹栈弹出栈顶一发。包内可见，唯一调用方是 {@link M1903A4FireService}。
     */
    static void popRound(ItemStack stack) {
        NbtCompound nbt = customData(stack);
        nbt.putInt(LOADED_ROUNDS_KEY, Math.max(0, getLoadedRounds(stack) - 1));
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    @Override
    public boolean onClicked(ItemStack rifle, ItemStack ammo, Slot slot, ClickType clickType,
                             PlayerEntity player, StackReference cursorStackReference) {
        if (clickType != ClickType.RIGHT || !tryReload(player, rifle, ammo)) {
            return false;
        }
        if (!player.getWorld().isClient) {
            cursorStackReference.set(ammo);
        }
        return true;
    }

    /** Loads one round; the single path shared by the ammunition item and the inventory click. / 装一发，弹药使用与背包点击共用。 */
    public static boolean tryReload(PlayerEntity player, ItemStack rifle, ItemStack ammo) {
        if (!(rifle.getItem() instanceof M1903A4Item) || !ammo.isOf(SparkDlcItems.ammo3006())) {
            return false;
        }
        if (getLoadedRounds(rifle) >= MAX_ROUNDS) {
            return false;
        }
        if (player.getWorld().isClient) {
            return true;
        }
        pushRound(rifle);
        if (!player.isCreative()) {
            ammo.decrement(1);
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            M1903A4Cooldowns.reload(serverPlayer);
            M1903A4Gunplay.onLoaded(serverPlayer);
            NbtCompound extra = new NbtCompound();
            extra.putString(M1903A4Rules.RECORD_ACTION, M1903A4Rules.ACTION_RELOAD);
            extra.putInt(M1903A4Rules.RECORD_LOADED_ROUNDS, getLoadedRounds(rifle));
            GameRecordManager.recordItemUse(serverPlayer, SparkDlcItems.M1903A4_ID, null, extra);
        }
        player.currentScreenHandler.sendContentUpdates();
        return true;
    }

    public static int getLoadedRounds(ItemStack stack) {
        NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (customData == null) {
            return 0;
        }
        return Math.max(0, Math.min(customData.copyNbt().getInt(LOADED_ROUNDS_KEY), MAX_ROUNDS));
    }

    private static void pushRound(ItemStack stack) {
        NbtCompound nbt = customData(stack);
        nbt.putInt(LOADED_ROUNDS_KEY, Math.min(getLoadedRounds(stack) + 1, MAX_ROUNDS));
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    private static NbtCompound customData(ItemStack stack) {
        NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
        return customData == null ? new NbtCompound() : customData.copyNbt();
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        int loaded = getLoadedRounds(stack);
        tooltip.add(Text.translatable("item.sparkdlc.m1903a4.tooltip.line1", loaded, MAX_ROUNDS)
                .formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.m1903a4.tooltip.line2").formatted(Formatting.GRAY));
        // The controls (owner 2026-12-05): hold right-click to scope, left-click to fire. / 操作方式（所有者 2026-12-05）：按住右键开镜，左键开火。
        tooltip.add(Text.translatable("item.sparkdlc.m1903a4.tooltip.line3").formatted(Formatting.GRAY));
        // One line per slot, top of the stack first (fires next), empty slots named as such.
        // 每个弹位一行，栈顶在前（下一发），空位显示为空。
        for (int slot = 0; slot < MAX_ROUNDS; slot++) {
            tooltip.add(slot < loaded
                    ? Text.translatable(SparkDlcItems.ammo3006().getTranslationKey()).formatted(Formatting.GRAY)
                    : Text.translatable("item.sparkdlc.m1903a4.tooltip.empty").formatted(Formatting.GRAY));
        }
        super.appendTooltip(stack, context, tooltip, type);
    }
}
