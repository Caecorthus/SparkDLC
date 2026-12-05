package dev.caecorthus.sparkdlc.role.civilian.orthopedist;

import dev.caecorthus.sparkdlc.health.WornOnlyByBodyDamage;
import java.util.List;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Equipment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * The Exoskeleton, leg equipment since the owner's 2026-12-04 change: a legs-slot {@link Equipment}, not an
 * {@code ArmorItem} (no armour material, so vanilla draws nothing of it on the body, as it stays hidden in a hand).
 * Its vanilla leg armour is its default attribute modifiers ({@link ExoskeletonRules#ARMOR}, set where it is
 * registered), which make it leg armour for the body-health pool too, and only body damage wears its durability
 * ({@link WornOnlyByBodyDamage}); worn out, it breaks and its effect ends with it. Right-click in hand wears it
 * (vanilla's equip swap), and the inventory's legs slot takes it like any leggings. Right-clicking another player puts
 * it on that player's legs ({@link ExoskeletonService#fit}). While worn it gives its whole effect
 * ({@link ExoskeletonService#takesEffect}). Any holder may use it.
 * 外骨骼，所有者 2026-12-04 改动后为腿部装备：腿部槽 {@link Equipment}，不是 {@code ArmorItem}（无护甲材质，因此原版不会在身上
 * 绘制它，与拿在手上时一样隐藏）。其原版腿部护甲来自默认属性修饰符（{@link ExoskeletonRules#ARMOR}，在注册处设置），这些属性
 * 同样使它成为部位血量池的腿部护甲，其耐久只由部位伤害损耗（{@link WornOnlyByBodyDamage}）；耐久耗尽即损坏，效果随之结束。
 * 手持右键即穿上（原版穿戴交换），背包的腿部槽也像普通护腿一样接受它。右键其他玩家则给对方穿上（{@link ExoskeletonService#fit}）。
 * 穿着时获得全部效果（{@link ExoskeletonService#takesEffect}）。任何持有者都能使用。
 */
public final class ExoskeletonItem extends Item implements Equipment, WornOnlyByBodyDamage {
    public ExoskeletonItem(Settings settings) {
        super(settings);
    }

    @Override
    public EquipmentSlot getSlotType() {
        return EquipmentSlot.LEGS;
    }

    @Override
    public RegistryEntry<SoundEvent> getEquipSound() {
        return SoundEvents.ITEM_ARMOR_EQUIP_IRON;
    }

    /** Right-click in hand: vanilla's equip swap onto the legs. / 手持右键：原版穿戴交换到腿部。 */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        return equipAndSwap(this, world, user, hand);
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (!(entity instanceof PlayerEntity target)) {
            return ActionResult.PASS;
        }
        if (user.getWorld().isClient) {
            return ActionResult.SUCCESS;
        }
        if (!(user instanceof ServerPlayerEntity serverUser)
                || !(target instanceof ServerPlayerEntity serverTarget)) {
            return ActionResult.PASS;
        }
        return ExoskeletonService.fit(serverUser, serverTarget, stack) ? ActionResult.SUCCESS : ActionResult.FAIL;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable(getTranslationKey() + ".tooltip.line1")
                .styled(style -> style.withColor(0x808080).withItalic(false)));
        tooltip.add(Text.translatable(getTranslationKey() + ".tooltip.line2")
                .styled(style -> style.withColor(0x808080).withItalic(false)));
    }
}
