package dev.caecorthus.sparkdlc.role.civilian.bartender;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.item.rope.RopeTargeting;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCarry;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

/**
 * A slotless menu: vanilla binds button presses to this open screen and syncs the server's strokes and fill level.
 * The glass never leaves its slot, so closing the screen needs no refund or inventory transfer.
 * 无槽位菜单：原版把按键绑定到当前界面，同步服务端的摇动次数和液面。酒杯始终留在原位，关闭时无需退款或转移物品。
 */
public final class ShakerScreenHandler extends ScreenHandler {
    public static final ScreenHandlerType<ShakerScreenHandler> TYPE = new ScreenHandlerType<>(
            (id, inventory) -> new ShakerScreenHandler(id, inventory.player, -1, ItemStack.EMPTY),
            FeatureFlags.VANILLA_FEATURES);
    public static final int LEFT = 0;
    public static final int RIGHT = 1;
    public static final int POUR = 2;
    public static final int RELEASE = 3;
    public static final int IDLE = -1;
    public static final int TOO_LITTLE = -2;
    public static final int TOO_MUCH = -3;

    private final Property strokes = addProperty(Property.create());
    private final Property fill = addProperty(Property.create());
    private final PlayerEntity holder;
    private final int slot;
    private final ItemStack glass;
    private final ItemStack recipe;
    private long nextStroke;
    private long startedPour;

    private ShakerScreenHandler(int syncId, PlayerEntity holder, int slot, ItemStack glass) {
        super(TYPE, syncId);
        this.holder = holder;
        this.slot = slot;
        this.glass = glass;
        this.recipe = glass.copy();
        fill.set(IDLE);
    }

    public static void register() {
        Registry.register(Registries.SCREEN_HANDLER, SparkDLC.id("cocktail_shaker"), TYPE);
    }

    static void open(ServerPlayerEntity player, int slot, ItemStack stack) {
        if (player.currentScreenHandler != player.playerScreenHandler || !player.playerScreenHandler.getCursorStack().isEmpty()
                || player.getInventory().getStack(slot) != stack || !BartenderMixing.pending(stack) || !mayMix(player)) {
            return;
        }
        player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (id, inventory, holder) -> new ShakerScreenHandler(id, holder, slot, stack), stack.getName()));
    }

    private static boolean mayMix(ServerPlayerEntity player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isUsingItem()
                && !GameWorldComponent.KEY.get(player.getWorld()).isPlayerDead(player.getUuid())
                && !Handcuffs.isCuffed(player) && !NoellesSilenceBridge.isSilenced(player)
                && !ControlExpertStun.isStunned(player) && !RopeTargeting.isControlled(player)
                && !PartygoerCarry.isCarried(player) && !TimeStops.isFrozen(player);
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return player == holder && player instanceof ServerPlayerEntity server
                && player.getInventory().getStack(slot) == glass && ItemStack.areEqual(glass, recipe) && mayMix(server);
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slot) {
        return ItemStack.EMPTY;
    }

    public int strokes() {
        return strokes.get();
    }

    /** Non-negative while pouring, in ticks. / 倒酒时为非负数，单位为刻。 */
    public int fill() {
        return fill.get();
    }

    @Override
    public void sendContentUpdates() {
        if (holder instanceof ServerPlayerEntity && fill() >= 0) {
            fill.set((int) Math.min(BartenderRules.FULL_GLASS_TICKS, holder.getWorld().getTime() - startedPour));
        }
        super.sendContentUpdates();
    }

    @Override
    public boolean onButtonClick(PlayerEntity player, int button) {
        if (player.currentScreenHandler != this || !canUse(player)) {
            return false;
        }
        long now = player.getWorld().getTime();
        if (strokes() < BartenderRules.SHAKES) {
            if (button != nextSide() || now < nextStroke) {
                return false;
            }
            strokes.set(strokes() + 1);
            nextStroke = now + BartenderRules.STROKE_TICKS;
            return true;
        }
        if (button == POUR && fill() < 0) {
            startedPour = now;
            fill.set(0);
            return true;
        }
        if (button == RELEASE && fill() >= 0) {
            stopPour((ServerPlayerEntity) player, now - startedPour);
            return true;
        }
        return false;
    }

    public int nextSide() {
        return strokes() % 2 == 0 ? LEFT : RIGHT;
    }

    private void stopPour(ServerPlayerEntity player, long ticks) {
        if (!BartenderRules.inPourBand(ticks)) {
            fill.set(ticks < BartenderRules.MIN_POUR_TICKS ? TOO_LITTLE : TOO_MUCH);
            return;
        }
        BartenderMixing.finish(glass);
        player.getInventory().markDirty();
        player.closeHandledScreen();
        player.playerScreenHandler.sendContentUpdates();
        player.playSoundToPlayer(SoundEvents.BLOCK_BREWING_STAND_BREW, SoundCategory.PLAYERS, 0.65F, 1.4F);
        player.sendMessage(Text.translatable("message.sparkdlc.bartender.ready", glass.getName()), true);
    }
}
