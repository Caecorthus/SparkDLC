package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.world.World;

/** Foreign items use the IDs carried by the original stacks. Never replace an installed item. */
public final class SceneItems extends Item {
    private final String kind;

    private SceneItems(String kind) {
        super(kind.equals("jetpack") ? new Settings().maxDamage(60) : new Settings().maxCount(1));
        this.kind = kind;
    }

    public static void register() {
        add("noellesroles", "a_bottle_of_water alchemist_buff_potion area_map calming_tea chocolate cooked_food "
                + "dogskin_plaster energizing_coffee flare jetpack lingshi magnet master_key_p mint_candies "
                + "noell_paperclip once_revolver pan passbook pocket_watch talisman toilet_poison toxin wreath");
        add("wathextras", "beer_pint cakeslice hot_chocolate milk_glass");
        add("watheextraitems", "charge_dust cigar cigarette coal_coke flow_dust highball");
        add("trainmurdermystery", "disguise_1 emoji_helmet");
        var oldVial = Identifier.of("trainmurdermystery:defense_vial");
        if (!Registries.ITEM.containsId(oldVial)) Registries.ITEM.addAlias(oldVial, Identifier.of("sparkdlc:defense_vial"));
        DoorInteraction.EVENT.register(ctx -> {
            if (!(ctx.getHandItem().getItem() instanceof SceneItems item) ||
                    !(ctx.getPlayer() instanceof ServerPlayerEntity p) || !ctx.isServerSide()
                    || LinkedMapScenes.items(p) == null || !(item.kind.equals("noell_paperclip") || item.kind.equals("master_key_p")))
                return DoorInteraction.DoorInteractionResult.PASS;
            var door = ctx.getEntity();
            if (door.isOpen() || door.isBlasted() || p.getItemCooldownManager().isCoolingDown(item))
                return DoorInteraction.DoorInteractionResult.DENY;
            if (item.kind.equals("noell_paperclip")) {
                if (door.isJammed() || !p.getMainHandStack().isOf(item)) return DoorInteraction.DoorInteractionResult.DENY;
            } else {
                door.setJammed(0);
                p.getItemCooldownManager().set(item, 200);
            }
            door.toggle(false);
            if (door.isOpen() && item.kind.equals("noell_paperclip")) p.getMainHandStack().decrement(1);
            door.sync();
            return DoorInteraction.DoorInteractionResult.HANDLED;
        });
        UseBlockCallback.EVENT.register((person, world, hand, hit) -> {
            var stack = person.getStackInHand(hand);
            if (!(stack.getItem() instanceof SceneItems item) || !item.kind.equals("toilet_poison")
                    || !(person instanceof ServerPlayerEntity p) || LinkedMapScenes.items(p) == null
                    || !(world.getBlockEntity(hit.getBlockPos()) instanceof MapToiletBlockEntity toilet)) return ActionResult.PASS;
            if (toilet.hasPoison()) return ActionResult.FAIL;
            toilet.setHasPoison(true, p.getUuid());
            stack.decrement(1);
            return ActionResult.SUCCESS;
        });
    }

    private static void add(String namespace, String paths) {
        for (var path : paths.split(" ")) {
            var id = Identifier.of(namespace, path);
            if (!Registries.ITEM.containsId(id)) Registry.register(Registries.ITEM, id, new SceneItems(path));
        }
    }

    static boolean canBuy(ServerPlayerEntity player, ItemStack goods) {
        return !(goods.getItem() instanceof SceneItems item) || !item.kind.equals("once_revolver")
                || GameWorldComponent.KEY.get(player.getServerWorld()).isInnocent(player);
    }

    static boolean is(ItemStack stack, String name) {
        return stack.getItem() instanceof SceneItems item && item.kind.equals(name);
    }

    @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        var stack = user.getStackInHand(hand);
        if (user instanceof ServerPlayerEntity p && !p.getItemCooldownManager().isCoolingDown(this)) {
            var scene = LinkedMapScenes.items(p);
            if (scene != null && scene.use(p, hand, kind, stack)) return TypedActionResult.success(p.getStackInHand(hand));
        }
        return TypedActionResult.pass(stack);
    }

    @Override public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity target, Hand hand) {
        if (user instanceof ServerPlayerEntity p && target instanceof ServerPlayerEntity other) {
            var scene = LinkedMapScenes.items(p);
            if (scene != null && scene == LinkedMapScenes.items(other) && scene.applyTo(p, other, kind, stack)) return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable(getTranslationKey() + ".tooltip").formatted(Formatting.GRAY));
    }
}
