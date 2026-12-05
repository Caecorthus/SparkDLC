package dev.caecorthus.sparkdlc.role.civilian.orthopedist;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheAttributes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Server side of the Exoskeleton: putting it on another player, whether a player's worn one takes effect, and the one
 * stamina modifier that mirrors that. The item in the legs slot is the whole state (since 2026-12-04; before, fitted
 * layers were counted in {@link OrthopedistPlayerComponent}, which now only reconciles the modifier each tick).
 * 外骨骼的服务端逻辑：给其他玩家穿上、某玩家穿着的外骨骼是否生效，以及与之保持一致的唯一体力修饰符。腿部槽里的物品就是全部
 * 状态（自 2026-12-04 起；此前装上的层数记在 {@link OrthopedistPlayerComponent} 中，它现在只在每刻校准修饰符）。
 */
public final class ExoskeletonService {
    /**
     * The wearer's modifier on Wathe's {@code max_sprint_time}. {@code ADD_MULTIPLIED_BASE},
     * amount {@link ExoskeletonRules#STAMINA_BONUS}: Wathe rewrites the attribute base to the role's maximum every tick
     * and reads the attribute value as the cap, so the wearer gets the role's base maximum twice more, and the Excellent
     * Physique trait's total multiplier applies on top. Wathe never reads the attribute for a role with infinite stamina,
     * so such a wearer carries the modifier without any stamina effect.
     * 穿戴者在 Wathe {@code max_sprint_time} 上的修饰符。{@code ADD_MULTIPLIED_BASE}，数值 {@link ExoskeletonRules#STAMINA_BONUS}：
     * Wathe 每刻把属性基础值改写为职业上限并以属性值作为体力上限，因此穿戴者再多得两份职业基础上限，体质优异词条的总乘区再叠加
     * 其上。无限体力的职业不会读取该属性，这类穿戴者带着修饰符但体力不受影响。
     */
    public static final Identifier STAMINA_MODIFIER_ID = SparkDLC.id("exoskeleton_stamina");

    private ExoskeletonService() {
    }

    /** Whether {@code entity} has an Exoskeleton in its legs slot. Side-safe. / {@code entity} 腿部槽里是否有外骨骼。两端通用。 */
    public static boolean isWorn(LivingEntity entity) {
        return entity.getEquippedStack(EquipmentSlot.LEGS).getItem() instanceof ExoskeletonItem;
    }

    /**
     * Whether {@code player}'s worn Exoskeleton takes effect now ({@link ExoskeletonRules#takesEffect}): the stamina
     * modifier and the Hunter's faster fracture both ask this. Reads the item and the round state, never the role.
     * {@code player} 穿着的外骨骼此刻是否生效（{@link ExoskeletonRules#takesEffect}）：体力修饰符与猎人骨折加速都问这里。只读物品
     * 与对局状态，从不读职业。
     */
    public static boolean takesEffect(PlayerEntity player) {
        return ExoskeletonRules.takesEffect(GameFunctions.isPlayerPlayingAndAlive(player), isWorn(player));
    }

    /**
     * {@code user} puts the held Exoskeleton on {@code target}'s legs. True when it was put on and one taken from the
     * stack; every refusal leaves both players' items untouched and tells the user why. Nothing is ever taken off the
     * target: a legs slot holding anything else is refused.
     * {@code user} 把手中的外骨骼穿到 {@code target} 腿上。穿上并从物品堆扣除一件时返回 true；任何拒绝都不动双方的物品，并告知
     * 使用者原因。从不替目标脱下任何东西：腿部槽有其他物品时拒绝。
     */
    public static boolean fit(ServerPlayerEntity user, ServerPlayerEntity target, ItemStack stack) {
        ItemStack legs = target.getEquippedStack(EquipmentSlot.LEGS);
        ExoskeletonRules.FitResult result = ExoskeletonRules.fitResult(
                isActivePlayer(user),
                isActivePlayer(target),
                user.squaredDistanceTo(target),
                user.canSee(target),
                isWorn(target),
                legs.isEmpty()
        );
        switch (result) {
            case UNAVAILABLE -> {
                user.sendMessage(Text.translatable("message.sparkdlc.exoskeleton.unavailable"), true);
                return false;
            }
            case OUT_OF_RANGE -> {
                user.sendMessage(Text.translatable("message.sparkdlc.exoskeleton.out_of_range"), true);
                return false;
            }
            case ALREADY_WORN -> {
                user.sendMessage(Text.translatable("message.sparkdlc.exoskeleton.already_worn",
                        target.getDisplayName()), true);
                return false;
            }
            case LEGS_TAKEN -> {
                user.sendMessage(Text.translatable("message.sparkdlc.exoskeleton.legs_taken",
                        target.getDisplayName()), true);
                return false;
            }
            case FIT -> {
            }
        }

        target.equipStack(EquipmentSlot.LEGS, stack.copyWithCount(1));
        stack.decrementUnlessCreative(1, user);
        user.sendMessage(Text.translatable("message.sparkdlc.exoskeleton.fitted_target", target.getDisplayName()), true);
        target.sendMessage(Text.translatable("message.sparkdlc.exoskeleton.received"), true);
        return true;
    }

    /**
     * Server only: makes the stamina modifier match {@code inEffect}. Taking it off also lowers a finite maximum and
     * clamps the live stamina to it, since Wathe only does that for a living player in a running round.
     * 仅服务端：让体力修饰符与 {@code inEffect} 一致。卸下时同时降低有限体力的上限并截断当前体力，因为 Wathe 只对进行中对局里的
     * 存活玩家这样做。
     */
    static void writeStaminaModifier(PlayerEntity player, boolean inEffect) {
        EntityAttributeInstance stamina = player.getAttributeInstance(WatheAttributes.MAX_SPRINT_TIME);
        if (stamina == null) {
            return;
        }
        boolean hadModifier = stamina.hasModifier(STAMINA_MODIFIER_ID);
        if (hadModifier) {
            stamina.removeModifier(STAMINA_MODIFIER_ID);
        }
        double bonus = ExoskeletonRules.staminaBonus(inEffect);
        if (bonus > 0.0D) {
            // Temporary: the worn item is what is saved, and the component's tick rewrites this after a load.
            // 临时修饰符：存档的是穿着的物品，读档后由组件的每刻校准重新写入。
            stamina.addTemporaryModifier(new EntityAttributeModifier(
                    STAMINA_MODIFIER_ID,
                    bonus,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE
            ));
        } else if (!hadModifier) {
            return;
        }

        PlayerStaminaComponent staminaComponent = PlayerStaminaComponent.KEY.get(player);
        if (bonus <= 0.0D && !staminaComponent.isInfiniteStamina()) {
            int maxSprintTime = (int) stamina.getValue();
            staminaComponent.setMaxSprintTime(maxSprintTime);
            staminaComponent.setSprintingTicks(Math.min(staminaComponent.getSprintingTicks(), maxSprintTime));
        }
        staminaComponent.sync();
    }

    private static boolean isActivePlayer(PlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player);
    }
}
