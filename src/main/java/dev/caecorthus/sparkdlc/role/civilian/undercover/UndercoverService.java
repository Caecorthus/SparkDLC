package dev.caecorthus.sparkdlc.role.civilian.undercover;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.sabotage.SabotageWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolInventoryRules;
import dev.caecorthus.sparkdlc.sabotage.SabotageRules;
import dev.caecorthus.sparkdlc.sabotage.SabotageType;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.component.type.UnbreakableComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/**
 * Server side of the reworked Undercover: entering stage 2 when the mask first goes on, the gun ban, the hack reward,
 * taking the mask off, the blackout look (invisible body, black leather), Speed I with the mask on in a blackout, and
 * the kill cooldown cut when the lights go out. Server thread only.
 * 重做后卧底的服务端：第一次戴上面具时进入第二阶段、禁枪、入侵奖励、摘面具、熄灯形态（身体隐身、黑色皮衣）、
 * 熄灯时戴面具的速度 I，以及灯灭时缩短击杀冷却。仅限服务端线程。
 *
 * <p>Owner 2026-11-30: the mask and the tomahawk are no longer taken out of another role's inventory, and whoever
 * holds them uses them ({@link UndercoverRoles#mayUseGear}; since 2026-12-02 a stage-1 Undercover too). What the items
 * themselves do works for any living holder: wearing the mask and taking it off, its Speed I in a blackout, the
 * tomahawk's kill, door breach and blackout cooldown cut. Stage 2 and what it brings (the tomahawk grant, thermal, the
 * own sabotage track, the gun ban, the blackout look, the immunities) stay the Undercover's.</p>
 * <p>负责人 2026-11-30：面具与战术斧不再从其他身份的背包里收走，谁持有谁能用（{@link UndercoverRoles#mayUseGear}；
 * 2026-12-02 起一阶段卧底也一样）。物品本身的效果对任何存活的持有者生效：戴上与摘下面具、熄灯时的速度 I、战术斧的击杀、
 * 拆门与熄灯缩短冷却。第二阶段及其带来的一切（发放战术斧、热成像、独立破坏轨道、禁枪、熄灯形态、免疫）仍只属于卧底。</p>
 */
public final class UndercoverService {
    /**
     * Marks the blackout outfit so only our own pieces are ever taken back. Renamed from its former-mod name on
     * 2026-11-20 (owner: "就数据可以改"); a stack saved with the old name is renamed on load (legacy.LegacyDataNames).
     * 标记熄灯黑衣，只收回我们自己发的。2026-11-20 起不再使用旧模组名（所有者：“就数据可以改”）；以旧名字保存的物品堆在
     * 载入时改名（legacy.LegacyDataNames）。
     */
    public static final String OUTFIT_MARKER = "sparkdlc_undercover_outfit";
    public static final int OUTFIT_COLOR = 0x1B1B1F;
    /** The Bell Ringer's echo skill id, vetoed on the Undercover. / 敲钟人回响的技能 id，对卧底否决。 */
    public static final Identifier BELL_ECHO_ACTION = Identifier.of("sparkdlc", "bell_echo");
    private static final int INVISIBILITY_TICKS = 60;
    private static final int SPEED_TICKS = 60;

    private UndercoverService() {
    }

    public static void tick(ServerWorld world) {
        long now = world.getTime();
        boolean blackout = WorldBlackoutComponent.KEY.get(world).isBlackoutActive();
        for (ServerPlayerEntity player : world.getPlayers()) {
            UndercoverPlayerComponent state = UndercoverPlayerComponent.KEY.get(player);
            boolean undercover = UndercoverRoles.isUndercover(player);
            boolean living = GameFunctions.isPlayerPlayingAndAlive(player);
            // Nobody loses the mask or the tomahawk for not being the Undercover (owner 2026-11-30). Entering stage 2
            // is still the role's: another role wearing the mask gets what the mask itself does, nothing of stage 2.
            // 不会因为不是卧底而被收走面具或战术斧（负责人 2026-11-30）。进入第二阶段仍只属于该职业：其他身份戴上面具只得到
            // 面具本身的效果，得不到第二阶段的任何东西。
            boolean livingUndercover = undercover && living;
            if (livingUndercover && !state.isStage2() && player.getEquippedStack(EquipmentSlot.HEAD)
                    .isOf(SparkDlcItems.cqcmMask())) {
                enterStage2(world, player, state);
            }
            boolean stage2 = livingUndercover && state.isStage2();
            if (stage2) {
                if (SabotageWorldComponent.KEY.get(world).readyTickFor(player.getUuid(), SabotageType.LIGHTS) == now) {
                    // Its own track just armed: say so to it alone. / 自己的轨道刚刚就绪：只告诉它自己。
                    player.sendMessage(Text.translatable("message.sparkdlc.undercover.sabotage_ready")
                            .formatted(Formatting.GOLD), false);
                    player.playSoundToPlayer(SparkDlcSounds.SABOTAGE_READY, SoundCategory.PLAYERS, 0.6F, 1.2F);
                }
                // Every tick: a gun swapped in through a slot never stays long enough to fire.
                // 每 tick 检查：通过槽位换进来的枪留不到能开火的时候。
                dropGuns(player);
            }
            maintainBlackoutLook(player, state, stage2 && blackout);
            // The mask's Speed I and the tomahawk's blackout cooldown cut are the items' own effects: they follow any
            // living holder, whatever the role or the Undercover's stage (UndercoverRoles#mayUseGear).
            // 面具的速度 I 与战术斧的熄灯缩短冷却是物品自身的效果：跟随任何存活的持有者，不论身份与卧底的阶段
            // （UndercoverRoles#mayUseGear）。
            maintainBlackoutSpeed(player, state, UndercoverRules.blackoutSpeed(living, blackout,
                    player.getEquippedStack(EquipmentSlot.HEAD).isOf(SparkDlcItems.cqcmMask())));
            trackKillCooldown(player, state, living && blackout, now);
            // Only the Undercover's outfit is ever put on above, so pieces on anyone whose outfit is off are strays.
            // 上面只会给卧底穿上黑衣，因此黑衣未穿的人身上的黑衣都是残留。
            if (!state.isOutfitOn()) {
                stripStrayOutfit(player);
            }
        }
    }

    private static void enterStage2(ServerWorld world, ServerPlayerEntity player, UndercoverPlayerComponent state) {
        state.enterStage2();
        state.markMaskBought();
        grantTomahawk(player);
        dropGuns(player);
        // Its own sabotage track starts armed, as if it had just hacked a box (owner 2026-10-19).
        // 它自己的破坏轨道从待命开始，与刚入侵完一样（负责人 2026-10-19）。
        SabotageWorldComponent.KEY.get(world).armUndercover(player.getUuid(),
                world.getTime() + SabotageRules.UNLOCK_DELAY_TICKS);
        player.sendMessage(Text.translatable("message.sparkdlc.undercover.stage2")
                .formatted(Formatting.GRAY), false);
        player.playSoundToPlayer(SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE.value(), SoundCategory.PLAYERS, 0.8F, 0.7F);
        TabletStateService.syncToTabletHolders(world);
    }

    private static void grantTomahawk(ServerPlayerEntity player) {
        Item tomahawk = SparkDlcItems.tacticalTomahawk();
        if (player.getInventory().contains(stack -> stack.isOf(tomahawk))) {
            return;
        }
        ItemStack stack = tomahawk.getDefaultStack();
        if (ShopEntry.insertStackInFreeSlot(player, stack)) {
            return;
        }
        // Hotbar full (the mask went on from another slot): the tomahawk takes the selected slot and what was there
        // moves to the main inventory. / 快捷栏已满（面具从别处戴上）：斧头占用当前选中槽，原物品移到主背包。
        PlayerInventory inventory = player.getInventory();
        ItemStack previous = inventory.getMainHandStack();
        inventory.setStack(inventory.selectedSlot, stack);
        if (!previous.isEmpty() && !inventory.insertStack(previous)) {
            player.dropItem(previous, false, true);
        }
    }

    /**
     * Stage 2 never holds a gun: any it has falls at its feet for others to take. A gun that can never become an item
     * entity (the serial pistols, whose drop guard would swallow the stack) is not dropped but left with its holder
     * (owner 2026-12-02: nothing deletes an item of a living holder because of the holder's role).
     * 第二阶段不持枪：身上的枪掉在脚下，别人可以捡。永远不能变成掉落物的枪（连环手枪，其丢弃防护会把物品堆吞掉）不丢，留在持有者
     * 身上（负责人 2026-12-02：不会因为持有者的身份而删除存活持有者的物品）。
     */
    private static void dropGuns(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (dropsAsGun(stack)) {
                inventory.setStack(slot, ItemStack.EMPTY);
                player.dropItem(stack, false, false);
            }
        }
        ItemStack cursor = player.currentScreenHandler.getCursorStack();
        if (dropsAsGun(cursor)) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            player.dropItem(cursor, false, false);
        }
    }

    private static boolean dropsAsGun(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(WatheItemTags.GUNS) && !SerialPistolInventoryRules.blocksDrop(stack);
    }

    /** Stage-2 guns never enter the inventory, from the ground or anywhere else. / 第二阶段的枪不会进背包，无论来自地上还是别处。 */
    public static boolean refusesStack(ServerPlayerEntity player, ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(WatheItemTags.GUNS) && UndercoverRoles.isLivingStage2(player);
    }

    /** +100 for a completed junction box hack (only stage 1 may hack). / 完成接线箱入侵 +100（只有第一阶段能入侵）。 */
    public static void onHackCompleted(ServerPlayerEntity player) {
        if (!UndercoverRoles.isUndercover(player) || UndercoverPlayerComponent.KEY.get(player).isStage2()) {
            return;
        }
        PlayerShopComponent.KEY.get(player).addToBalance(UndercoverRules.HACK_REWARD);
        player.sendMessage(Text.translatable("message.sparkdlc.undercover.hack_reward", UndercoverRules.HACK_REWARD)
                .formatted(Formatting.GOLD), true);
    }

    /** Empty hand, Shift + right-click: the mask goes back into the hotbar; stage 2 stays. / 空手 Shift + 右键：面具回到快捷栏；第二阶段不变。 */
    public static void takeMaskOff(ServerPlayerEntity player) {
        ItemStack worn = player.getEquippedStack(EquipmentSlot.HEAD);
        if (!worn.isOf(SparkDlcItems.cqcmMask()) || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        if (!ShopEntry.insertStackInFreeSlot(player, worn.copy())) {
            player.sendMessage(Text.translatable("message.sparkdlc.undercover.mask_no_room"), true);
            return;
        }
        player.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.playSoundToPlayer(SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.PLAYERS, 0.8F, 1.2F);
    }

    /**
     * The mask, the tomahawk and the blackout outfit never leave their holder: no drop, no death drop. Read from the
     * item alone, so it holds for whoever carries them.
     * 面具、战术斧与熄灯黑衣永不离开持有者：不能丢弃，死亡也不掉落。只看物品本身，因此对任何携带者都成立。
     */
    public static boolean isBound(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.isOf(SparkDlcItems.cqcmMask()) || stack.isOf(SparkDlcItems.tacticalTomahawk())) {
            return true;
        }
        NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
        return data != null && data.contains(OUTFIT_MARKER);
    }

    /**
     * Stage 2 in a global blackout: invisible body and black leather (owner 2026-10-19). Kept idempotent every tick:
     * the replaced armour is saved once, only our own pieces come off, only our own invisibility is removed.
     * 第二阶段遇上全局熄灯：身体隐身并穿上黑色皮衣（负责人 2026-10-19）。每 tick 幂等维护：
     * 被替换的护甲只保存一次，只收回我们自己的衣服，只移除我们自己给的隐身。
     */
    private static void maintainBlackoutLook(ServerPlayerEntity player, UndercoverPlayerComponent state, boolean wanted) {
        if (wanted) {
            if (!state.isOutfitOn()) {
                state.putOutfitOn(player.getEquippedStack(EquipmentSlot.CHEST),
                        player.getEquippedStack(EquipmentSlot.LEGS), player.getEquippedStack(EquipmentSlot.FEET));
            }
            equipIfMissing(player, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE);
            equipIfMissing(player, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS);
            equipIfMissing(player, EquipmentSlot.FEET, Items.LEATHER_BOOTS);
            StatusEffectInstance current = player.getStatusEffect(StatusEffects.INVISIBILITY);
            if (current != null && current.getDuration() > INVISIBILITY_TICKS) {
                // Someone else's longer invisibility (a Professor serum) took over: it is theirs to end.
                // 别人更长的隐身（教授血清）接管了：由它自己结束。
                state.setOwnsInvisibility(false);
            } else if (current == null || (state.ownsInvisibility() && current.getDuration() < INVISIBILITY_TICKS / 2)) {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, INVISIBILITY_TICKS, 0,
                        false, false, false));
                state.setOwnsInvisibility(true);
            }
            return;
        }
        takeOutfitAndInvisibilityOff(player, state);
    }

    /**
     * Role change, reset and death: the outfit, our invisibility and our Speed I all come off.
     * 身份变更、重置与死亡：收回黑衣、我们给的隐身与速度 I。
     */
    public static void takeBlackoutLookOff(ServerPlayerEntity player, UndercoverPlayerComponent state) {
        takeOutfitAndInvisibilityOff(player, state);
        releaseBlackoutSpeed(player, state);
    }

    /**
     * The look alone. The tick uses this one: Speed I is decided by {@link #maintainBlackoutSpeed} right after, and a
     * masked holder of another role keeps the Speed without ever wearing the look, so releasing it here would remove
     * and re-add the effect every tick.
     * 仅外观。每 tick 走这里：速度 I 由紧随其后的 {@link #maintainBlackoutSpeed} 决定，而其他身份的面具佩戴者有速度却从不
     * 穿上外观，在这里释放速度会让效果每 tick 被移除又重新添加。
     */
    private static void takeOutfitAndInvisibilityOff(ServerPlayerEntity player, UndercoverPlayerComponent state) {
        if (state.isOutfitOn()) {
            ItemStack[] saved = state.takeOutfitOff();
            restore(player, EquipmentSlot.CHEST, saved[0]);
            restore(player, EquipmentSlot.LEGS, saved[1]);
            restore(player, EquipmentSlot.FEET, saved[2]);
        }
        if (state.ownsInvisibility()) {
            state.setOwnsInvisibility(false);
            StatusEffectInstance current = player.getStatusEffect(StatusEffects.INVISIBILITY);
            // Ours never runs longer than INVISIBILITY_TICKS; anything longer was extended by another source.
            // 我们给的隐身从不超过 INVISIBILITY_TICKS；更长的说明被其他来源延长了。
            if (current != null && current.getDuration() <= INVISIBILITY_TICKS) {
                player.removeStatusEffect(StatusEffects.INVISIBILITY);
            }
        }
    }

    /**
     * Speed I while the mask is on in a blackout (owner 2026-10-20), owned like the invisibility: short and refreshed,
     * no particles (a stage-2 body is invisible), and a stronger or longer Speed from anyone else is left alone.
     * 熄灯时戴着面具获得速度 I（负责人 2026-10-20），归属方式与隐身相同：短时长续期、无粒子（二阶段的身体是隐身的），
     * 别人给的更强或更长的速度不去碰。
     */
    private static void maintainBlackoutSpeed(ServerPlayerEntity player, UndercoverPlayerComponent state,
                                              boolean wanted) {
        if (!wanted) {
            releaseBlackoutSpeed(player, state);
            return;
        }
        StatusEffectInstance current = player.getStatusEffect(StatusEffects.SPEED);
        if (current != null && !isOwnSpeedShape(current)) {
            // Someone else's stronger or longer Speed took over: it is theirs to end.
            // 别人更强或更长的速度接管了：由它自己结束。
            state.setOwnsSpeed(false);
        } else if (current == null || (state.ownsSpeed() && current.getDuration() < SPEED_TICKS / 2)) {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, SPEED_TICKS,
                    UndercoverRules.BLACKOUT_SPEED_AMPLIFIER, false, false, true));
            state.setOwnsSpeed(true);
        }
    }

    private static void releaseBlackoutSpeed(ServerPlayerEntity player, UndercoverPlayerComponent state) {
        if (!state.ownsSpeed()) {
            return;
        }
        state.setOwnsSpeed(false);
        StatusEffectInstance current = player.getStatusEffect(StatusEffects.SPEED);
        // Speed I is the weakest Speed, so ours never hides another one underneath.
        // 速度 I 是最弱的速度，我们的效果下面不会藏着别的速度。
        if (current != null && isOwnSpeedShape(current)) {
            player.removeStatusEffect(StatusEffects.SPEED);
        }
    }

    /** Ours is never stronger than Speed I, infinite, or longer than SPEED_TICKS. / 我们给的速度不强于速度 I、不是无限、不长于 SPEED_TICKS。 */
    private static boolean isOwnSpeedShape(StatusEffectInstance effect) {
        return effect.getAmplifier() == UndercoverRules.BLACKOUT_SPEED_AMPLIFIER && !effect.isInfinite()
                && effect.getDuration() <= SPEED_TICKS;
    }

    /**
     * Forgets a kill cooldown that stopped running (ran out, or an admin cleared it); in a blackout a longer one is cut
     * to 3 s (owner 2026-10-20). Only kills record the end tick, so a door breach cooldown is never cut.
     * 忘掉已经不在跑的击杀冷却（自然结束或被管理员清除）；熄灯时更长的击杀冷却缩到 3 秒（负责人 2026-10-20）。
     * 只有击杀会记录结束 tick，所以拆门冷却永远不会被缩短。
     */
    private static void trackKillCooldown(ServerPlayerEntity player, UndercoverPlayerComponent state, boolean blackout,
                                          long now) {
        if (state.killCooldownEndTick() == 0L) {
            return;
        }
        Item tomahawk = SparkDlcItems.tacticalTomahawk();
        ItemCooldownManager cooldowns = player.getItemCooldownManager();
        if (!cooldowns.isCoolingDown(tomahawk)) {
            state.setKillCooldownEndTick(0L);
            return;
        }
        if (UndercoverRules.blackoutCutsKillCooldown(blackout, state.killCooldownEndTick() - now)) {
            cooldowns.set(tomahawk, UndercoverRules.TOMAHAWK_BLACKOUT_KILL_COOLDOWN_TICKS);
            state.setKillCooldownEndTick(now + UndercoverRules.TOMAHAWK_BLACKOUT_KILL_COOLDOWN_TICKS);
        }
    }

    /**
     * Outfit pieces outside an active blackout look (a crash mid-blackout, a reload) are left-overs: take them off.
     * The mask and the tomahawk are never swept (owner 2026-11-30): they stay with whoever holds them.
     * 不在熄灯形态中的黑衣（熄灯中崩溃、重载）都是残留：直接收走。面具与战术斧从不清扫（负责人 2026-11-30）：谁持有就留在谁身上。
     */
    private static void stripStrayOutfit(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (isOutfit(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
            }
        }
    }

    private static void equipIfMissing(ServerPlayerEntity player, EquipmentSlot slot, Item piece) {
        ItemStack worn = player.getEquippedStack(slot);
        if (isOutfit(worn)) {
            return;
        }
        player.equipStack(slot, outfitPiece(player, piece));
    }

    private static void restore(ServerPlayerEntity player, EquipmentSlot slot, ItemStack saved) {
        if (isOutfit(player.getEquippedStack(slot)) || player.getEquippedStack(slot).isEmpty()) {
            player.equipStack(slot, saved);
        }
    }

    private static boolean isOutfit(ItemStack stack) {
        NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
        return data != null && data.contains(OUTFIT_MARKER);
    }

    private static ItemStack outfitPiece(ServerPlayerEntity player, Item item) {
        ArmorItem piece = (ArmorItem) item;
        ItemStack stack = piece.getDefaultStack();
        stack.set(DataComponentTypes.DYED_COLOR, new DyedColorComponent(OUTFIT_COLOR, false));
        // Plain leather armour (owner 2026-12-01: chest 3, legs 2, boots 1, no toughness), the vanilla defaults of the
        // leather item, plus netherite's knockback resistance under the same vanilla per-slot id. A stack's own list
        // replaces the item's defaults whole (an empty one falls back to them), so the leather defaults are copied in.
        // The body-health pool reads the same attributes (health.BodyArmor). Unbreakable: a piece without durability
        // always protects at full value and is never worn, by body damage or by vanilla.
        // 普通皮革护甲（负责人 2026-12-01：胸甲 3、护腿 2、靴子 1，无韧性），即皮革物品的原版默认值，再以同一个原版槽位 id 加上
        // 下界合金的击退抗性。物品堆自身的列表会整体取代物品的默认值（空列表则退回默认值），因此把皮革的默认值复制进来。部位血量池
        // 读取同样的属性（health.BodyArmor）。无法破坏：没有耐久的穿戴物始终按满值防护，部位伤害与原版都不会损耗它。
        stack.set(DataComponentTypes.ATTRIBUTE_MODIFIERS, piece.getAttributeModifiers().with(
                EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE,
                new EntityAttributeModifier(Identifier.ofVanilla("armor." + piece.getType().getName()),
                        UndercoverRules.KNOCKBACK_RESISTANCE_PER_PIECE, EntityAttributeModifier.Operation.ADD_VALUE),
                AttributeModifierSlot.forEquipmentSlot(piece.getSlotType())));
        // Curse of Binding keeps it on through the limited inventory's armour slots; the glint stays hidden.
        // 绑定诅咒让它在受限物品栏的盔甲栏里也脱不下；附魔光效隐藏。
        RegistryEntry<Enchantment> binding = player.getRegistryManager().get(RegistryKeys.ENCHANTMENT)
                .getEntry(Enchantments.BINDING_CURSE).orElse(null);
        if (binding != null) {
            ItemEnchantmentsComponent.Builder enchantments = new ItemEnchantmentsComponent.Builder(
                    ItemEnchantmentsComponent.DEFAULT);
            enchantments.add(binding, 1);
            stack.set(DataComponentTypes.ENCHANTMENTS, enchantments.build().withShowInTooltip(false));
        }
        stack.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, false);
        stack.set(DataComponentTypes.UNBREAKABLE, new UnbreakableComponent(false));
        NbtCompound marker = new NbtCompound();
        marker.putBoolean(OUTFIT_MARKER, true);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(marker));
        stack.set(DataComponentTypes.ITEM_NAME, Text.translatable("item.sparkdlc.undercover_outfit"));
        return stack;
    }

    /** Role assigned or reset: start clean, taking back anything still on. / 分配身份或重置：先收回仍在身上的东西，再从干净状态开始。 */
    public static void reset(ServerPlayerEntity player) {
        UndercoverPlayerComponent state = UndercoverPlayerComponent.KEY.get(player);
        takeBlackoutLookOff(player, state);
        state.reset();
    }

    /** Death: the outfit and our invisibility come off; stage 2 itself is round state. / 死亡：收回黑衣与隐身；第二阶段本身属于本局状态。 */
    public static void afterDeath(ServerPlayerEntity victim) {
        takeBlackoutLookOff(victim, UndercoverPlayerComponent.KEY.get(victim));
    }

    /** Nothing is granted at the start: money comes from RoleEconomyService, the mask from the shop. / 开局不发放任何东西：钱来自 RoleEconomyService，面具来自商店。 */
    public static void assignForRole(ServerPlayerEntity player) {
        reset(player);
    }
}
