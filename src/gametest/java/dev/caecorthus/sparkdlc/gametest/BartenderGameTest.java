package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderMixing;
import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderRules;
import dev.caecorthus.sparkdlc.role.civilian.bartender.ShakerScreenHandler;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.inventory.StackReference;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.ClickType;
import net.minecraft.util.Hand;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.item.BaseSpiritItem;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Real ingredient, use and menu paths without a Bartender role. / 不分配酒保职业，走真实的加料、使用和菜单路径。 */
public final class BartenderGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void shakeThenPourBeforeDrinking(TestContext context) {
        ServerPlayerEntity holder = player(context.getWorld());
        ItemStack glass = new ItemStack(ModItems.BASE_SPIRIT);
        holder.setStackInHand(Hand.MAIN_HAND, glass);
        Slot slot = holder.playerScreenHandler.getSlot(36);
        ItemStack sugar = new ItemStack(SparkDlcItems.emberSugar());
        glass.onClicked(sugar, slot, ClickType.RIGHT, holder, StackReference.EMPTY);
        context.assertTrue(sugar.isEmpty() && BartenderMixing.pending(glass), "adding sugar only prepares the glass");
        BaseSpiritItem.addIngredient(glass, BartenderRules.ICE_CUBE_ID);
        BaseSpiritItem.addIngredient(glass, BartenderRules.GHOSTFLAME_BITTERS_ID);
        glass.finishUsing(context.getWorld(), holder);
        context.assertTrue(!glass.isEmpty() && !holder.hasStatusEffect(StatusEffects.SPEED),
                "a mid-sip swap cannot drink an unfinished glass");
        glass.use(context.getWorld(), holder, Hand.MAIN_HAND);
        context.assertTrue(!holder.isUsingItem() && holder.currentScreenHandler instanceof ShakerScreenHandler,
                "right-click opens the shaker instead of starting a sip");
        ShakerScreenHandler menu = (ShakerScreenHandler) holder.currentScreenHandler;
        context.assertTrue(!menu.onButtonClick(holder, ShakerScreenHandler.POUR), "no pouring before shaking");
        for (int i = 0; i < 6; i++) {
            int side = i % 2 == 0 ? ShakerScreenHandler.LEFT : ShakerScreenHandler.RIGHT;
            context.runAtTick(2 + i * 4, () -> context.assertTrue(menu.onButtonClick(holder, side), "alternate sides"));
        }
        context.runAtTick(24, () -> {
            menu.onButtonClick(holder, ShakerScreenHandler.POUR);
            menu.onButtonClick(holder, ShakerScreenHandler.RELEASE);
            context.assertTrue(menu.fill() == ShakerScreenHandler.TOO_LITTLE && BartenderMixing.pending(glass),
                    "an early release needs another pour, not another recipe");
            menu.onButtonClick(holder, ShakerScreenHandler.POUR);
        });
        context.runAtTick(50, () -> {
            menu.onButtonClick(holder, ShakerScreenHandler.RELEASE);
            context.assertTrue(holder.currentScreenHandler == holder.playerScreenHandler && holder.getMainHandStack() == glass
                    && !BartenderMixing.pending(glass) && glass.getMaxUseTime(holder) == 1,
                    "pouring leaves the instant drink in hand");
            checkSignature(context, holder, glass);
            context.complete();
        });
    }

    private static void checkSignature(TestContext context, ServerPlayerEntity holder, ItemStack glass) {
        holder.getInventory().setStack(1, new ItemStack(Items.STICK));
        holder.getItemCooldownManager().set(Items.STICK, 100);
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(holder);
        stamina.setMaxSprintTime(200);
        stamina.setSprintingTicks(0);
        stamina.setExhausted(true);
        glass.finishUsing(context.getWorld(), holder);
        StatusEffectInstance speed = holder.getStatusEffect(StatusEffects.SPEED);
        context.assertTrue(glass.isEmpty() && speed != null && speed.getDuration() == 6 * 20
                && !holder.getItemCooldownManager().isCoolingDown(Items.STICK)
                && !stamina.isExhausted() && stamina.getSprintingTicks() == 200, "iced Life and Death takes effect once");
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void changingTheGlassInvalidatesTheAttempt(TestContext context) {
        ServerPlayerEntity holder = player(context.getWorld());
        ItemStack glass = new ItemStack(ModItems.BASE_SPIRIT);
        holder.setStackInHand(Hand.MAIN_HAND, glass);
        BaseSpiritItem.addIngredient(glass, BartenderRules.RUM_ID);
        glass.onClicked(ItemStack.EMPTY, holder.playerScreenHandler.getSlot(36), ClickType.RIGHT, holder,
                StackReference.EMPTY);
        context.runAtTick(3, () -> {
            context.assertTrue(holder.currentScreenHandler instanceof ShakerScreenHandler, "empty cursor opens shaker");
            ShakerScreenHandler menu = (ShakerScreenHandler) holder.currentScreenHandler;
            holder.setStackInHand(Hand.MAIN_HAND, glass.copy());
            context.assertTrue(!menu.canUse(holder), "a second glass with the same recipe cannot inherit progress");
            holder.closeHandledScreen();
            context.assertTrue(BartenderMixing.pending(holder.getMainHandStack()), "cancel keeps the ingredients");
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void liqueurOnlyDoublesBenefits(TestContext context) {
        ServerPlayerEntity holder = player(context.getWorld());
        ItemStack legacy = legacyDrink(BartenderRules.RUM_ID, BartenderRules.SPECIAL_LIQUEUR_ID);
        ItemStack changed = legacy.copy();
        legacy.finishUsing(context.getWorld(), holder);
        StatusEffectInstance blindness = holder.getStatusEffect(StatusEffects.BLINDNESS);
        context.assertTrue(legacy.isEmpty() && blindness != null && blindness.getDuration() == 3 * 20,
                "old drinks remain finished and the base penalty stays at three seconds");
        context.assertTrue(!BaseSpiritItem.addIngredient(changed, BartenderRules.RUM_ID) && !BartenderMixing.pending(changed),
                "failed additions do not spoil a finished drink");
        BaseSpiritItem.addIngredient(changed, BartenderRules.ICE_CUBE_ID);
        context.assertTrue(BartenderMixing.pending(changed), "adding ice requires a new mix");
        ItemStack iced = legacyDrink(BartenderRules.RUM_ID, BartenderRules.SPECIAL_LIQUEUR_ID, BartenderRules.ICE_CUBE_ID);
        context.assertTrue(iced.getMaxUseTime(holder) == 20, "ice halves the sip");
        iced.finishUsing(context.getWorld(), holder);
        StatusEffectInstance speed = holder.getStatusEffect(StatusEffects.SPEED);
        context.assertTrue(speed != null && speed.getDuration() == 30 * 20, "double the retuned rum duration");
        context.complete();
    }

    private static ItemStack legacyDrink(String... ids) {
        ItemStack glass = new ItemStack(ModItems.BASE_SPIRIT);
        NbtList ingredients = new NbtList();
        for (String id : ids) {
            ingredients.add(NbtString.of(id));
        }
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, glass, nbt -> nbt.put("ingredients", ingredients));
        return glass;
    }

    private static ServerPlayerEntity player(ServerWorld world) {
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                new GameProfile(UUID.randomUUID(), "Mixologist"), SyncedClientOptions.createDefault());
        new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                ConnectedClientData.createDefault(player.getGameProfile(), false)) {
            @Override
            public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            }
        };
        return player;
    }
}
