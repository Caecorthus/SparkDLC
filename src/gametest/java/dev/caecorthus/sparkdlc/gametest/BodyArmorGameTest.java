package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyArmor;
import dev.caecorthus.sparkdlc.health.BodyArmorSlot;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.WornOnlyByBodyDamage;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearItems;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverService;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageSources;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Per-part armour of the body-health pool: the pure arithmetic ({@link BodyDamageRules#armorReduction},
 * {@link BodyDamageRules#passThrough}, the armoured {@link BodyDamageRules#apply(int[], Set, int, float[])},
 * {@link BodyDamageRules#armorWear}), the vanilla armour attributes a piece is read by ({@link BodyArmor#of}) and
 * those of the four DLC pieces and the Undercover's leather, and {@link BodyDamageService#damageThroughArmor} on a
 * real server player: the reduction, the wear, a piece breaking, a source that bypasses armour, and vanilla's own
 * armour wear staying off the DLC pieces. The expected numbers are
 * worked out by hand from the rule, not read from the code under test. The vanilla hook in a running round is
 * {@link BodyDamageGameTest}'s; with nothing worn every number there is what it was before armour existed.
 *
 * <p>The player is a plain {@code ServerPlayerEntity} that never joins and is in no round:
 * {@code damageThroughArmor} is not gated, and no hit here is lethal.</p>
 *
 * 部位血量池的分部位护甲：纯算术（{@link BodyDamageRules#armorReduction}、{@link BodyDamageRules#passThrough}、带护甲的
 * {@link BodyDamageRules#apply(int[], Set, int, float[])}、{@link BodyDamageRules#armorWear}）、读取穿戴物所依据的
 * 原版护甲属性（{@link BodyArmor#of}）以及四件 DLC 护甲与卧底皮衣的这些属性，以及在真实服务端玩家身上的
 * {@link BodyDamageService#damageThroughArmor}：减免、损耗、穿戴物损坏、无视护甲的来源，以及原版自身的护甲损耗不作用于
 * DLC 护甲。期望数值依据规则手工算出，而非取自被测代码。
 * 进行中对局里的原版钩子由 {@link BodyDamageGameTest} 检验；什么都不穿时，那里的每个数值都与护甲出现之前相同。
 *
 * <p>玩家是一个从未加入、也不在任何对局中的普通 {@code ServerPlayerEntity}：{@code damageThroughArmor} 不做开关判断，
 * 这里也没有任何致死的受击。</p>
 */
public final class BodyArmorGameTest implements FabricGameTest {
    private static final Set<BodyPart> EVERY_PART = EnumSet.allOf(BodyPart.class);
    private static final Set<BodyPart> HEAD = EnumSet.of(BodyPart.HEAD);
    private static final Set<BodyPart> CHEST = EnumSet.of(BodyPart.CHEST);
    private static final Set<BodyPart> LEFT_ARM = EnumSet.of(BodyPart.LEFT_ARM);
    private static final float TOLERANCE = 1.0E-4F;

    /**
     * The reduction is vanilla's armour formula: full diamond (20 armour, 8 toughness) leaves 3 of a 10-point hit,
     * the floor is a fifth of the armour, the cap is 80 %; durability scales the base values before the slot's
     * coefficients, and the head offset comes after.
     * 减免即原版护甲公式：全套钻石甲（20 护甲、8 韧性）让 10 点的一击剩下 3 点，下限为护甲的五分之一，上限为 80%；耐久先缩放
     * 基础值再套用槽位系数，头部的偏移量在其后加上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theReductionIsTheVanillaArmourFormula(TestContext context) {
        near(BodyDamageRules.damageLeft(10.0F, 20.0F, 8.0F), 3.0F, "full diamond against 10");
        near(BodyDamageRules.armorReduction(2.0F, 20.0F, 9.0F), 0.78118F, "20 armour, 9 toughness against 2");
        near(BodyDamageRules.armorReduction(20.0F, 7.0F, 0.0F), 0.056F, "the floor: a fifth of 7 armour");
        near(BodyDamageRules.armorReduction(0.0F, 30.0F, 0.0F), 0.8F, "the cap: 20 effective points");
        near(BodyDamageRules.armorReduction(5.0F, 0.0F, 0.0F), 0.0F, "no armour");

        // Vest 8 / 3 in the chest slot: 20 armour, 9 toughness. / 防弹衣 8 / 3 在胸部槽：20 护甲、9 韧性。
        near(BodyDamageRules.passThrough(BodyArmorSlot.CHEST, 8.0F, 3.0F, 1.0F, 2.0F), 0.21882F, "the vest against 2");
        near(BodyDamageRules.passThrough(BodyArmorSlot.CHEST, 8.0F, 3.0F, 1.0F, 10.0F), 0.29412F, "the vest against 10");
        // Half worn: 10 armour, 4.5 toughness. / 耐久过半：10 护甲、4.5 韧性。
        near(BodyDamageRules.passThrough(BodyArmorSlot.CHEST, 8.0F, 3.0F, 0.5F, 2.0F), 0.6256F,
                "a half-worn vest against 2");
        // Rys-T 2.5 / 2 in the head slot: 16 armour, 8 toughness. / Rys-T 2.5 / 2 在头部槽：16 护甲、8 韧性。
        near(BodyDamageRules.passThrough(BodyArmorSlot.HEAD, 2.5F, 2.0F, 1.0F, 2.0F), 0.38F, "the Rys-T against 2");
        near(BodyDamageRules.passThrough(BodyArmorSlot.HEAD, 2.5F, 2.0F, 1.0F, 10.0F), 0.46F, "the Rys-T against 10");
        // Nothing left of it: the offset alone, 1 armour. / 耐久耗尽：只剩偏移量，1 点护甲。
        near(BodyDamageRules.passThrough(BodyArmorSlot.HEAD, 2.5F, 2.0F, 0.0F, 2.0F), 0.992F, "a spent Rys-T against 2");
        // Mask 1 / 0 in the head slot: 7 armour. / 面具 1 / 0 在头部槽：7 护甲。
        near(BodyDamageRules.passThrough(BodyArmorSlot.HEAD, 1.0F, 0.0F, 1.0F, 2.0F), 0.76F, "the mask against 2");
        // 5 / 2 in the legs slot: 15 armour, 6 toughness. / 5 / 2 在腿部槽：15 护甲、6 韧性。
        near(BodyDamageRules.passThrough(BodyArmorSlot.LEGS, 5.0F, 2.0F, 1.0F, 7.0F), 0.48F, "5 / 2 leggings against 7");

        near(BodyDamageRules.durabilityRatio(110, 55), 0.5F, "half of 110");
        near(BodyDamageRules.durabilityRatio(70, 70), 0.0F, "all of 70 lost");
        near(BodyDamageRules.durabilityRatio(0, 0), 1.0F, "a piece without durability");

        check(BodyArmorSlot.of(BodyPart.HEAD) == BodyArmorSlot.HEAD
                        && BodyArmorSlot.of(BodyPart.CHEST) == BodyArmorSlot.CHEST
                        && BodyArmorSlot.of(BodyPart.ABDOMEN) == BodyArmorSlot.CHEST
                        && BodyArmorSlot.of(BodyPart.LEFT_ARM) == BodyArmorSlot.CHEST
                        && BodyArmorSlot.of(BodyPart.RIGHT_ARM) == BodyArmorSlot.CHEST
                        && BodyArmorSlot.of(BodyPart.LEFT_LEG) == BodyArmorSlot.LEGS
                        && BodyArmorSlot.of(BodyPart.RIGHT_LEG) == BodyArmorSlot.LEGS,
                "head; chest, abdomen and arms; legs");
        context.complete();
    }

    /**
     * Each target's share is reduced by its own factor; what a part cannot absorb overflows without a second
     * reduction; a hit on a part already at zero meets no armour; with every factor 1 the armoured hit is the plain
     * one. Wear is one durability per vanilla point that landed on what the piece covers, at least 1.
     * 每个目标部位的份额按各自的系数减免；吸收不了的部分溢出时不再减免；落在已归零部位上的一击不经过护甲；所有系数为 1 时，
     * 带护甲的受击与普通受击完全一致。损耗为落在穿戴物覆盖部位上的每点原版伤害一点耐久，至少 1 点。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sharesAreReducedPartByPartAndOverflowIsNotReducedAgain(TestContext context) {
        float vestAgainst10 = BodyDamageRules.passThrough(BodyArmorSlot.CHEST, 8.0F, 3.0F, 1.0F, 10.0F);
        float helmetAgainst10 = BodyDamageRules.passThrough(BodyArmorSlot.HEAD, 2.5F, 2.0F, 1.0F, 10.0F);

        // 100 points on the whole body share 7, 18, 15, 12, 12, 14, 14, 4, 4; behind a vest (0.294) the chest, abdomen
        // and arms take 5, 4, 4, 4 of theirs. / 全身 100 点按 7、18、15、12、12、14、14、4、4 分担；防弹衣（0.294）之后，
        // 胸、腹、双臂各自只承受 5、4、4、4 点。
        int[] pool = fullPool();
        checkPool(BodyDamageRules.targetShares(pool, EVERY_PART, 100), "the shares of 100",
                7, 18, 15, 12, 12, 14, 14, 4, 4);
        int absorbed = BodyDamageRules.apply(pool, EVERY_PART, 100, factors(1.0F, vestAgainst10, 1.0F, 1.0F));
        checkPool(pool, "100 points behind a vest", 28, 80, 66, 56, 56, 51, 51, 16, 16);
        check(absorbed == 60, "the pool absorbed " + absorbed + " of 100 behind a vest");

        // 100 points on a head with 5 left, behind a Rys-T (0.46): 46 pass, the head takes 5, and 41 overflow to the
        // rest (8, 6, 6, 5, 6, 6, 2, 2) whatever those parts wear.
        // 100 点落在只剩 5 点的头部，隔着 Rys-T（0.46）：通过 46 点，头部吸收 5 点，其余 41 点溢出到其他部位
        // （8、6、6、5、6、6、2、2），与那些部位穿着什么无关。
        for (float chestFactor : new float[] {1.0F, vestAgainst10}) {
            pool = pool(5, 85, 70, 60, 60, 65, 65, 20, 20);
            absorbed = BodyDamageRules.apply(pool, HEAD, 100, factors(helmetAgainst10, chestFactor, 1.0F, 1.0F));
            checkPool(pool, "overflow behind a chest factor of " + chestFactor, 0, 77, 64, 54, 55, 59, 59, 18, 18);
            check(absorbed == 46, "46 points passed the helmet, the pool absorbed " + absorbed);
        }

        // A hit on an arm already at zero is overflow from the start: no armour, no share for the vest to wear on.
        // 落在已归零手臂上的一击从一开始就是溢出：不经过护甲，也没有可供防弹衣损耗的份额。
        pool = pool(35, 85, 70, 0, 60, 65, 65, 20, 20);
        int[] plain = pool.clone();
        BodyDamageRules.apply(pool, LEFT_ARM, 38, factors(1.0F, vestAgainst10, 1.0F, 1.0F));
        BodyDamageRules.apply(plain, LEFT_ARM, 38);
        checkPool(pool, "38 points on an arm at zero, behind a vest", plain);
        check(total(plain) == 420 - 38, "the whole 38 points landed");
        checkPool(BodyDamageRules.targetShares(pool(35, 85, 70, 0, 60, 65, 65, 20, 20), LEFT_ARM, 38),
                "the shares of a hit on an arm at zero", 0, 0, 0, 0, 0, 0, 0, 0, 0);

        // Every factor 1: the plain hit, to the point. / 所有系数为 1：与普通受击逐点一致。
        for (int damage : new int[] {1, 7, 20, 99, 250, 480, 1000}) {
            for (Set<BodyPart> targets : Arrays.asList(EVERY_PART, HEAD, CHEST, LEFT_ARM, EnumSet.noneOf(BodyPart.class))) {
                int[] armoured = pool(12, 85, 3, 60, 0, 65, 30, 20, 0);
                plain = armoured.clone();
                int withFactors = BodyDamageRules.apply(armoured, targets, damage, factors(1.0F, 1.0F, 1.0F, 1.0F));
                int without = BodyDamageRules.apply(plain, targets, damage);
                checkPool(armoured, damage + " points on " + targets + " with every factor 1", plain);
                check(withFactors == without, "the absorbed damage differs: " + withFactors + " and " + without);
            }
        }

        check(BodyDamageRules.armorWear(2.0F, 13, 20) == 1, "2 points, 13 of 20 on the vest: 1.3 rounds to 1");
        check(BodyDamageRules.armorWear(10.0F, 62, 100) == 6, "10 points, 62 of 100 on the vest: 6.2 rounds to 6");
        check(BodyDamageRules.armorWear(10.0F, 100, 100) == 10, "a 10-point hit on the head alone wears 10");
        check(BodyDamageRules.armorWear(0.2F, 2, 2) == 1, "any share wears at least 1");
        check(BodyDamageRules.armorWear(10.0F, 0, 100) == 0, "no share, no wear");
        context.complete();
    }

    /**
     * The DLC pieces carry their base values as vanilla armour attributes in their own slot (owner 2026-12-01; the
     * Exoskeleton's 3 / 0 on the legs with 100 durability, owner 2026-12-04) and their durability by default, and are
     * still one to a stack; the mask keeps its knockback resistance. A piece is read in its own slot only, any worn
     * piece counts by the same rule (a diamond chestplate is 8 / 2), the multiplier operations fold as vanilla folds
     * them, and a piece without armour or toughness protects nothing.
     * DLC 护甲默认在各自槽位以原版护甲属性携带其基础值（负责人 2026-12-01；外骨骼在腿部为 3 / 0、耐久 100，负责人
     * 2026-12-04）并带有耐久，仍然每组一个；面具保留其击退抗性。穿戴物只在自己的槽位读取，任何穿戴物都按同一规则计算（钻石胸甲为
     * 8 / 2），乘法运算按原版方式折算，没有护甲也没有韧性的穿戴物不提供防护。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDlcPiecesCarryVanillaArmourAndDurability(TestContext context) {
        checkItem(BearItems.RYS_T, EquipmentSlot.HEAD, "the Rys-T", 2.5F, 2.0F, 70);
        checkItem(SparkDlcItems.bodyguardVest(), EquipmentSlot.CHEST, "the vest", 8.0F, 3.0F, 110);
        checkItem(SparkDlcItems.cqcmMask(), EquipmentSlot.HEAD, "the mask", 1.0F, 0.0F, 45);
        checkItem(SparkDlcItems.exoskeleton(), EquipmentSlot.LEGS, "the Exoskeleton", 3.0F, 0.0F, 100);
        near((float) attribute(new ItemStack(SparkDlcItems.cqcmMask()), EquipmentSlot.HEAD,
                EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE), 0.1F, "the mask's knockback resistance");
        check(SparkDlcItems.bodyguardVest() instanceof WornOnlyByBodyDamage
                        && SparkDlcItems.cqcmMask() instanceof WornOnlyByBodyDamage
                        && BearItems.RYS_T instanceof WornOnlyByBodyDamage
                        && SparkDlcItems.exoskeleton() instanceof WornOnlyByBodyDamage
                        && !(Items.IRON_HELMET instanceof WornOnlyByBodyDamage),
                "only the DLC pieces are worn by body damage alone");

        check(BodyArmor.of(new ItemStack(SparkDlcItems.bodyguardVest()), EquipmentSlot.HEAD).equals(BodyArmor.NONE)
                        && BodyArmor.of(new ItemStack(BearItems.RYS_T), EquipmentSlot.CHEST).equals(BodyArmor.NONE),
                "a piece gives nothing outside its own slot");
        for (EquipmentSlot elsewhere : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            check(BodyArmor.of(new ItemStack(SparkDlcItems.exoskeleton()), elsewhere).equals(BodyArmor.NONE),
                    "the Exoskeleton gives nothing in the " + elsewhere.getName() + " slot");
        }
        check(BodyArmor.of(new ItemStack(Items.DIAMOND_CHESTPLATE), EquipmentSlot.CHEST)
                        .equals(new BodyArmor(8.0F, 2.0F)),
                "a diamond chestplate is 8 / 2");
        check(BodyArmor.of(new ItemStack(Items.TURTLE_HELMET), EquipmentSlot.HEAD).equals(new BodyArmor(2.0F, 0.0F)),
                "a turtle helmet is 2 / 0");
        for (Item plain : new Item[] {Items.CARVED_PUMPKIN, Items.PLAYER_HEAD, Items.WITHER_SKELETON_SKULL,
                Items.ELYTRA, Items.STONE}) {
            BodyArmor none = BodyArmor.of(new ItemStack(plain), EquipmentSlot.HEAD);
            check(!none.protects() && !BodyArmor.of(new ItemStack(plain), EquipmentSlot.CHEST).protects(),
                    plain + " protects nothing: " + none);
        }
        check(!BodyArmor.of(ItemStack.EMPTY, EquipmentSlot.HEAD).protects(), "an empty slot protects nothing");

        // 3 + 1 added, +50 % of that, then ×1.5 of the total: 9; a main-hand modifier is not the head's; a negative
        // total reads as 0. / 加 3 + 1，再加其 50%，最后整体 ×1.5：9；主手修饰符不属于头部；总和为负时读作 0。
        ItemStack folded = new ItemStack(Items.STONE);
        folded.set(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.builder()
                .add(EntityAttributes.GENERIC_ARMOR, modifier("a", 3.0, EntityAttributeModifier.Operation.ADD_VALUE),
                        AttributeModifierSlot.HEAD)
                .add(EntityAttributes.GENERIC_ARMOR, modifier("b", 1.0, EntityAttributeModifier.Operation.ADD_VALUE),
                        AttributeModifierSlot.ARMOR)
                .add(EntityAttributes.GENERIC_ARMOR,
                        modifier("c", 0.5, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                        AttributeModifierSlot.HEAD)
                .add(EntityAttributes.GENERIC_ARMOR,
                        modifier("d", 0.5, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
                        AttributeModifierSlot.ANY)
                .add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS,
                        modifier("e", -2.0, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.HEAD)
                .add(EntityAttributes.GENERIC_ARMOR, modifier("f", 7.0, EntityAttributeModifier.Operation.ADD_VALUE),
                        AttributeModifierSlot.MAINHAND)
                .build());
        BodyArmor value = BodyArmor.of(folded, EquipmentSlot.HEAD);
        check(value.equals(new BodyArmor(9.0F, 0.0F)), "the folded modifiers are " + value + ", expected 9 / 0");
        context.complete();
    }

    /**
     * The Undercover's blackout leather (owner 2026-12-01) is plain vanilla leather armour: chestplate 3, leggings 2,
     * boots 1, no toughness, unbreakable, with a netherite piece's knockback resistance. A 10-point hit leaves 0.9
     * of the chest's parts (7.5 armour) and 0.952 of the legs' (6 armour, the floor of a fifth), nothing covers the
     * head, and however hard the hits the pieces never wear. The pieces are made by the Undercover's own private
     * factory, by name.
     * 卧底的熄灯皮衣（负责人 2026-12-01）就是普通的原版皮革护甲：胸甲 3、护腿 2、靴子 1，无韧性，无法破坏，并带有一件下界合金
     * 护甲的击退抗性。10 点的一击让胸部槽覆盖的部位剩 0.9（7.5 护甲），腿部剩 0.952（6 护甲，取五分之一的下限），头部无人覆盖；
     * 无论受击多重，衣服都不损耗。
     * 衣服由卧底自己的私有工厂方法按名称调用制成。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theUndercoverLeatherIsLeatherBodyArmour(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "undercover_leather");
        ItemStack chest = outfitPiece(player, Items.LEATHER_CHESTPLATE);
        ItemStack legs = outfitPiece(player, Items.LEATHER_LEGGINGS);
        ItemStack feet = outfitPiece(player, Items.LEATHER_BOOTS);
        checkPiece(chest, EquipmentSlot.CHEST, "the outfit chestplate", 3.0F);
        checkPiece(legs, EquipmentSlot.LEGS, "the outfit leggings", 2.0F);
        checkPiece(feet, EquipmentSlot.FEET, "the outfit boots", 1.0F);

        player.equipStack(EquipmentSlot.CHEST, chest);
        player.equipStack(EquipmentSlot.LEGS, legs);
        player.equipStack(EquipmentSlot.FEET, feet);
        float[] factors = BodyDamageService.armorPassThrough(player, 10.0F);
        check(factors != null, "the outfit protects");
        near(factors[BodyPart.HEAD.ordinal()], 1.0F, "nothing covers the head");
        for (BodyPart part : BodyArmorSlot.CHEST.parts()) {
            near(factors[part.ordinal()], 0.9F, "the " + part.id() + " behind the leather chestplate");
        }
        near(factors[BodyPart.LEFT_LEG.ordinal()], 0.952F, "the left leg behind the leather leggings");
        near(factors[BodyPart.RIGHT_LEG.ordinal()], 0.952F, "the right leg behind the leather leggings");

        // Far more than any leather durability lands on chest and legs: nothing wears, nothing breaks.
        // 远超任何皮革耐久的伤害落在胸部与腿部：没有损耗，也不会损坏。
        DamageSource blast = context.getWorld().getDamageSources().explosion(null, null);
        for (int hits = 0; hits < 10; hits++) {
            BodyHealthComponent.KEY.get(player).restoreAll();
            hit(player, EVERY_PART, 30.0F, blast);
        }
        check(player.getEquippedStack(EquipmentSlot.CHEST) == chest
                        && player.getEquippedStack(EquipmentSlot.LEGS) == legs
                        && chest.getDamage() == 0 && legs.getDamage() == 0,
                "the outfit is still worn and whole: " + chest.getDamage() + " / " + legs.getDamage());
        near(BodyDamageService.armorPassThrough(player, 10.0F)[BodyPart.CHEST.ordinal()], 0.9F,
                "the chest after the hits");
        context.complete();
    }

    /**
     * A hit through what the player wears: each covered part takes its reduced share, each piece that reduced one
     * wears by the vanilla points that landed on it, and the next hit is reduced by the durability that is left.
     * Nothing worn, the plain {@code damage}, or a source that bypasses armour: no reduction and no wear.
     * 隔着玩家穿戴物的一击：每个被覆盖的部位承受减免后的份额，每件减免过份额的穿戴物按落在其上的原版伤害点数损耗，下一击按
     * 剩余耐久减免。什么都不穿、普通的 {@code damage}、或无视护甲的来源：既不减免也不损耗。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitThroughArmourIsReducedAndWearsThePiece(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "armour_hit");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        DamageSources sources = context.getWorld().getDamageSources();
        DamageSource blast = sources.explosion(null, null);

        check(BodyDamageService.armorPassThrough(player, 10.0F) == null, "nothing worn, nothing protected");
        hit(player, EVERY_PART, 10.0F, blast);
        checkPool(body, "10 points on the whole body, nothing worn", 28, 67, 55, 48, 48, 51, 51, 16, 16);

        ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
        ItemStack helmet = new ItemStack(BearItems.RYS_T);
        player.equipStack(EquipmentSlot.CHEST, vest);
        player.equipStack(EquipmentSlot.HEAD, helmet);
        float[] factors = BodyDamageService.armorPassThrough(player, 10.0F);
        check(factors != null, "a vest and a Rys-T protect");
        near(factors[BodyPart.HEAD.ordinal()], 0.46F, "the head behind the Rys-T");
        for (BodyPart part : BodyArmorSlot.CHEST.parts()) {
            near(factors[part.ordinal()], 0.29412F, "the " + part.id() + " behind the vest");
        }
        check(factors[BodyPart.LEFT_LEG.ordinal()] == 1.0F && factors[BodyPart.RIGHT_LEG.ordinal()] == 1.0F
                        && factors[BodyPart.LEFT_FOOT.ordinal()] == 1.0F
                        && factors[BodyPart.RIGHT_FOOT.ordinal()] == 1.0F,
                "nothing covers the legs or the feet");

        // Shares 7, 18, 15, 12, 12, 14, 14, 4, 4: the head takes 7 × 0.46 = 3, the vest's parts 5, 4, 4, 4. The helmet
        // wears 10 × 7 / 100 = 1, the vest 10 × 57 / 100 = 6.
        // 份额 7、18、15、12、12、14、14、4、4：头部承受 7 × 0.46 = 3，防弹衣覆盖的部位承受 5、4、4、4。头盔损耗
        // 10 × 7 / 100 = 1，防弹衣损耗 10 × 57 / 100 = 6。
        body.restoreAll();
        check(!hit(player, EVERY_PART, 10.0F, blast), "nothing vital is at zero");
        checkPool(body, "10 points on the whole body, vest and Rys-T", 32, 80, 66, 56, 56, 51, 51, 16, 16);
        check(helmet.getDamage() == 1 && vest.getDamage() == 6,
                "the helmet lost " + helmet.getDamage() + " and the vest " + vest.getDamage());
        // 104 of 110 left: 18.9 armour, 8.5 toughness. / 剩 104 / 110：18.9 护甲、8.5 韧性。
        near(BodyDamageService.armorPassThrough(player, 10.0F)[BodyPart.CHEST.ordinal()], 0.34056F,
                "the chest behind a vest that lost 6");

        // The head alone: 20 points behind 0.389 (15.79 armour, 7.89 toughness at 69 of 70) are 8, and the helmet
        // wears the whole 2.
        // 只打头部：20 点隔着 0.389（剩 69 / 70 时为 15.79 护甲、7.89 韧性）为 8 点，头盔损耗全部 2 点。
        body.restoreAll();
        hit(player, HEAD, 2.0F, blast);
        checkPool(body, "2 points on the head behind a Rys-T", 27, 85, 70, 60, 60, 65, 65, 20, 20);
        check(helmet.getDamage() == 3 && vest.getDamage() == 6, "only the helmet wears: " + helmet.getDamage()
                + " and " + vest.getDamage());

        // No armour for the plain damage, nor for a source that bypasses it. / 普通伤害与无视护甲的来源都不计护甲。
        body.restoreAll();
        BodyDamageService.damage(player, EVERY_PART, 100, null, GameConstants.DeathReasons.VANILLA_DEATH);
        checkPool(body, "100 plain points", 28, 67, 55, 48, 48, 51, 51, 16, 16);
        body.restoreAll();
        hit(player, EVERY_PART, 10.0F, sources.magic());
        checkPool(body, "10 points of magic", 28, 67, 55, 48, 48, 51, 51, 16, 16);
        check(helmet.getDamage() == 3 && vest.getDamage() == 6, "neither wears a piece: " + helmet.getDamage()
                + " and " + vest.getDamage());

        // A hit on an arm at zero is overflow: no reduction, no wear. / 落在已归零手臂上的一击属于溢出：不减免、不损耗。
        body.restoreAll();
        body.setHealth(BodyPart.LEFT_ARM, 0);
        hit(player, LEFT_ARM, 3.8F, blast);
        check(body.totalHealth() == 420 - 38, "38 points on an arm at zero leave " + body.totalHealth());
        check(vest.getDamage() == 6, "the vest did not wear: " + vest.getDamage());
        context.complete();
    }

    /**
     * A piece whose durability runs out breaks and leaves its slot; the hit that breaks it is still reduced by what
     * the piece had before it.
     * 耐久耗尽的穿戴物会损坏并离开槽位；打坏它的那一击仍按它此前的耐久减免。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWornOutPieceBreaksAndLeavesItsSlot(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "armour_break");
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        DamageSource blast = context.getWorld().getDamageSources().explosion(null, null);

        // 2 of 45 left on the mask: 0.27 armour plus the offset, a 1 % reduction; 30 points pass as 30 and wear 3.
        // 面具剩 2 / 45：0.27 护甲加偏移量，减免约 1%；30 点通过后仍为 30 点，损耗 3 点。
        ItemStack mask = new ItemStack(SparkDlcItems.cqcmMask());
        mask.setDamage(43);
        player.equipStack(EquipmentSlot.HEAD, mask);
        hit(player, HEAD, 3.0F, blast);
        checkPool(body, "3 points on the head behind a mask about to break", 5, 85, 70, 60, 60, 65, 65, 20, 20);
        check(player.getEquippedStack(EquipmentSlot.HEAD).isEmpty(), "the mask broke and left the head slot");

        // A whole mask: 7 armour against 2 is 0.76, so 20 points are 15, and it wears 2.
        // 完好的面具：7 护甲对 2 点为 0.76，因此 20 点变为 15 点，损耗 2 点。
        body.restoreAll();
        mask = new ItemStack(SparkDlcItems.cqcmMask());
        player.equipStack(EquipmentSlot.HEAD, mask);
        hit(player, HEAD, 2.0F, blast);
        checkPool(body, "2 points on the head behind a mask", 20, 85, 70, 60, 60, 65, 65, 20, 20);
        check(mask.getDamage() == 2 && player.getEquippedStack(EquipmentSlot.HEAD) == mask, "the mask lost "
                + mask.getDamage());

        // A hit far larger than the durability breaks the piece, it does not wrap around.
        // 远大于耐久的一击会打坏穿戴物，而不会溢出回绕。
        body.restoreAll();
        ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
        player.equipStack(EquipmentSlot.CHEST, vest);
        hit(player, LEFT_ARM, Float.MAX_VALUE, blast);
        check(player.getEquippedStack(EquipmentSlot.CHEST).isEmpty(), "the vest broke");
        context.complete();
    }

    /**
     * Vanilla's own armour wear does not touch a DLC piece ({@link WornOnlyByBodyDamage}) outside a round either,
     * although its vanilla armour now softens the hit there: an anvil on a mask and a hit on a vest leave their
     * durability alone, while vanilla armour next to them wears as always. In a round, see
     * {@code BodyDamageGameTest}.
     * 在对局之外，原版自身的护甲损耗同样不作用于 DLC 护甲（{@link WornOnlyByBodyDamage}），尽管其原版护甲如今会在那里减免受击：
     * 铁砧砸在面具上、打在防弹衣上的一击都不动它们的耐久，而旁边的原版护甲照常损耗。对局中的情形见 {@code BodyDamageGameTest}。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void vanillaArmourWearStaysOffBodyArmour(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "armour_vanilla_wear");
        endJoinProtection(player);
        DamageSources sources = context.getWorld().getDamageSources();
        ItemStack mask = new ItemStack(SparkDlcItems.cqcmMask());
        ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
        ItemStack leggings = new ItemStack(Items.IRON_LEGGINGS);
        player.equipStack(EquipmentSlot.HEAD, mask);
        player.equipStack(EquipmentSlot.CHEST, vest);
        player.equipStack(EquipmentSlot.LEGS, leggings);

        // An anvil on a worn helmet: vanilla wears the helmet (damageHelmet), takes a quarter off, then wears every
        // armour piece (damageArmor) by max(1, 3 / 4) = 1.
        // 铁砧砸在所戴头盔上：原版先损耗头盔（damageHelmet）并减去四分之一，再让每件护甲损耗（damageArmor）
        // max(1, 3 / 4) = 1 点。
        Entity anvil = EntityType.FALLING_BLOCK.create(context.getWorld());
        check(anvil != null, "no falling block entity");
        float health = player.getHealth();
        player.timeUntilRegen = 0;
        check(player.damage(sources.fallingAnvil(anvil), 4.0F), "an anvil hurts a player outside a round");
        check(player.getHealth() < health, "vanilla health dropped outside a round");
        check(leggings.getDamage() == 1, "vanilla leggings wear as always: " + leggings.getDamage());
        check(mask.getDamage() == 0 && vest.getDamage() == 0, "vanilla wore the mask by " + mask.getDamage()
                + " and the vest by " + vest.getDamage());
        check(BodyHealthComponent.KEY.get(player).totalHealth() == BodyHealthRules.TOTAL_MAX,
                "outside a round the pool is untouched");
        context.complete();
    }

    // ---- Helpers ----

    private static boolean hit(ServerPlayerEntity player, Set<BodyPart> targets, float amount, DamageSource source) {
        return BodyDamageService.damageThroughArmor(player, targets, amount, source, null,
                GameConstants.DeathReasons.VANILLA_DEATH).killRan();
    }

    private static void checkItem(Item item, EquipmentSlot slot, String what, float armor, float toughness,
                                  int durability) {
        ItemStack stack = new ItemStack(item);
        BodyArmor value = BodyArmor.of(stack, slot);
        check(value.armor() == armor && value.toughness() == toughness,
                what + " carries " + value + ", expected " + armor + " / " + toughness);
        check(attribute(stack, slot, EntityAttributes.GENERIC_ARMOR) == armor
                        && attribute(stack, slot, EntityAttributes.GENERIC_ARMOR_TOUGHNESS) == toughness,
                what + "'s vanilla attributes are not " + armor + " / " + toughness);
        check(stack.isDamageable() && stack.getMaxDamage() == durability && stack.getDamage() == 0,
                what + " has " + stack.getMaxDamage() + " durability, expected " + durability);
        check(stack.getMaxCount() == 1, what + " stacks to " + stack.getMaxCount());
    }

    private static void checkPiece(ItemStack stack, EquipmentSlot slot, String what, float armor) {
        BodyArmor value = BodyArmor.of(stack, slot);
        check(value.armor() == armor && value.toughness() == 0.0F,
                what + " carries " + value + ", expected " + armor + " / 0");
        check(attribute(stack, slot, EntityAttributes.GENERIC_ARMOR) == armor,
                what + "'s vanilla armour attribute is not " + armor);
        near((float) attribute(stack, slot, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE), 0.1F,
                what + "'s knockback resistance");
        check(stack.contains(DataComponentTypes.UNBREAKABLE) && !stack.isDamageable(), what + " is unbreakable");
    }

    /** {@code UndercoverService.outfitPiece}, private, by name. / 私有的 {@code UndercoverService.outfitPiece}，按名称调用。 */
    private static ItemStack outfitPiece(ServerPlayerEntity player, Item item) {
        try {
            Method factory = UndercoverService.class.getDeclaredMethod("outfitPiece", ServerPlayerEntity.class,
                    Item.class);
            factory.setAccessible(true);
            return (ItemStack) factory.invoke(null, player, item);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot make an Undercover outfit piece: " + failure);
        }
    }

    /**
     * What {@code attribute} comes to on a player who wears only {@code stack}, in {@code slot}: vanilla's own
     * attribute instance, with the stack's modifiers for that slot added to a fresh one.
     * 只在 {@code slot} 穿着 {@code stack} 的玩家身上 {@code attribute} 的数值：原版自己的属性实例，把该物品堆在这个槽位的修饰符
     * 加到一个新实例上。
     */
    private static double attribute(ItemStack stack, EquipmentSlot slot, RegistryEntry<EntityAttribute> attribute) {
        EntityAttributeInstance instance = new EntityAttributeInstance(attribute, ignored -> {
        });
        stack.applyAttributeModifiers(slot, (which, modifier) -> {
            if (which.equals(attribute)) {
                instance.addTemporaryModifier(modifier);
            }
        });
        return instance.getValue();
    }

    private static EntityAttributeModifier modifier(String name, double value,
                                                    EntityAttributeModifier.Operation operation) {
        return new EntityAttributeModifier(Identifier.of("sparkdlc", "gametest_" + name), value, operation);
    }

    /** Pass-through factors by slot. / 按槽位给出的穿透系数。 */
    private static float[] factors(float head, float chest, float legs, float feet) {
        float[] factors = new float[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            factors[part.ordinal()] = switch (BodyArmorSlot.of(part)) {
                case HEAD -> head;
                case CHEST -> chest;
                case LEGS -> legs;
                case FEET -> feet;
            };
        }
        return factors;
    }

    /**
     * A real server player that never joins the server, as in {@link BodyDamageGameTest}: vulnerable like any player,
     * with a connection that goes nowhere.
     * 与 {@link BodyDamageGameTest} 中相同的、从未加入服务器的真实服务端玩家：与任何玩家一样会受伤，带有一个不通向任何地方的
     * 连接。
     */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-body-armor-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(!player.isSpectator() && !player.isCreative(), "a new server player is in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    /**
     * Ends the 60 ticks in which a fresh server player refuses damage (private, never ticked here; by name, as in
     * {@link BodyDamageGameTest}). / 结束新服务端玩家拒绝伤害的 60 刻（私有字段，这里从不 tick；按名称访问，同
     * {@link BodyDamageGameTest}）。
     */
    private static void endJoinProtection(ServerPlayerEntity player) {
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot end the join protection of the test player: " + failure);
        }
    }

    private static int[] pool(int head, int chest, int abdomen, int leftArm, int rightArm, int leftLeg, int rightLeg,
                              int leftFoot, int rightFoot) {
        return new int[] {head, chest, abdomen, leftArm, rightArm, leftLeg, rightLeg, leftFoot, rightFoot};
    }

    private static int[] fullPool() {
        return pool(35, 85, 70, 60, 60, 65, 65, 20, 20);
    }

    private static int total(int[] pool) {
        return Arrays.stream(pool).sum();
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] values = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            values[part.ordinal()] = body.health(part);
        }
        checkPool(values, what, expected);
    }

    private static void checkPool(int[] actual, String what, int... expected) {
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void near(float actual, float expected, String what) {
        check(Math.abs(actual - expected) <= TOLERANCE, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
