package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneClimate;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.*;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

/** Temporary round effects. No timers, lights or balances are shared across copies. */
final class SceneItemEffects {
    private final ServerWorld world;
    private final SceneClimate climate;
    private final Map<UUID, Mood> moods = new HashMap<>();
    private final Map<BlockPos,Long> lights = new HashMap<>();
    private final Map<UUID,Integer> deposits = new HashMap<>();
    private static final String ONCE_REVOLVER = "SceneOnceRevolver";
    private static final class Mood {
        long freezeUntil, halfUntil, recoverUntil;
        float last;
    }

    SceneItemEffects(ServerWorld world, SceneClimate climate) {
        this.world = world;
        this.climate = climate;
    }

    private static void effect(ServerPlayerEntity p, RegistryEntry<StatusEffect> type, int ticks, int strength) {
        p.addStatusEffect(new StatusEffectInstance(type, ticks, strength, true, false));
    }

    private Mood mood(ServerPlayerEntity player) {
        return moods.computeIfAbsent(player.getUuid(), id -> {
            var state = new Mood();
            state.last = PlayerMoodComponent.KEY.get(player).getMood();
            return state;
        });
    }

    private static void recover(ServerPlayerEntity p, float amount) {
        var component = PlayerMoodComponent.KEY.get(p);
        component.setMood(Math.min(1F, component.getMood()+amount));
        component.sync();
    }

    private static boolean equip(ServerPlayerEntity player, EquipmentSlot slot, ItemStack stack) {
        if (!player.getEquippedStack(slot).isEmpty()) return false;
        player.equipStack(slot, stack.split(1));
        return true;
    }

    private boolean transfer(ServerPlayerEntity p, ItemStack stack) {
        var shop = PlayerShopComponent.KEY.get(p);
        var data = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
        UUID token = data.containsUuid("SceneDeposit") ? data.getUuid("SceneDeposit") : null;
        int value = token == null ? 0 : deposits.getOrDefault(token, 0);
        if (value > 0) {
            if (shop.getBalance() > Integer.MAX_VALUE-value) return false;
            deposits.remove(token);
            data.remove("SceneDeposit");
            shop.addToBalance(value);
        } else {
            value = shop.getBalance();
            if (value <= 0) return false;
            token = UUID.randomUUID();
            deposits.put(token, value);
            data.putUuid("SceneDeposit", token);
            shop.setBalance(0);
        }
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
        p.sendMessage(Text.translatable(data.containsUuid("SceneDeposit") ? "scene.deposit" : "scene.withdraw", value),true);
        p.getItemCooldownManager().set(stack.getItem(), 10);
        return true;
    }

    boolean applyTo(ServerPlayerEntity p, ServerPlayerEntity other, String kind, ItemStack stack) {
        if (p.squaredDistanceTo(other) > 25 || p.getItemCooldownManager().isCoolingDown(stack.getItem())) return false;
        switch (kind) {
            case "dogskin_plaster" -> mood(other).freezeUntil = world.getTime()+600;
            case "alchemist_buff_potion" -> effect(other, List.of(StatusEffects.SPEED, StatusEffects.JUMP_BOOST,
                    StatusEffects.NIGHT_VISION, StatusEffects.RESISTANCE).get(world.random.nextInt(4)),600,0);
            case "toxin" -> effect(other,StatusEffects.POISON,200,0);
            case "pan" -> {
                effect(other,StatusEffects.SLOWNESS,40,3);
                p.getItemCooldownManager().set(stack.getItem(),100);
                return true;
            }
            default -> { return false; }
        }
        stack.decrement(1);
        return true;
    }

    boolean use(ServerPlayerEntity p, Hand hand, String kind, ItemStack stack) {
        long now = world.getTime();
        switch (kind) {
            case "a_bottle_of_water" -> { climate.drink(p); recover(p,.1F); }
            case "lingshi", "cooked_food", "cakeslice" -> { p.getHungerManager().add(5,.6F); recover(p,.25F); }
            case "mint_candies" -> recover(p,.35F);
            case "chocolate" -> mood(p).freezeUntil=now+300;
            case "calming_tea" -> { climate.drinkOther(p); mood(p).halfUntil=now+1200; }
            case "energizing_coffee" -> {
                climate.drinkOther(p);
                mood(p).recoverUntil=now+600;
                effect(p, StatusEffects.SPEED,600,0);
            }
            case "highball", "beer_pint" -> {
                climate.drinkOther(p);
                recover(p,.3F);
                effect(p,StatusEffects.NAUSEA,100,0);
            }
            case "hot_chocolate" -> { climate.drinkOther(p); recover(p,.3F); p.setFrozenTicks(0); }
            case "milk_glass" -> { climate.drinkOther(p); p.removeStatusEffect(StatusEffects.POISON); recover(p,.12F); }
            case "cigarette", "cigar" -> {
                recover(p,kind.equals("cigar")?.25F:.15F);
                world.spawnParticles(ParticleTypes.SMOKE,p.getX(),p.getEyeY(),p.getZ(),8,.15,.1,.15,.02);
            }
            case "flow_dust" -> effect(p,StatusEffects.SPEED,200,1);
            case "charge_dust" -> effect(p,StatusEffects.HASTE,200,1);
            case "coal_coke" -> { p.setFrozenTicks(0); effect(p,StatusEffects.FIRE_RESISTANCE,200,0); }
            case "disguise_1" -> effect(p,StatusEffects.INVISIBILITY,200,0);
            case "jetpack" -> { return equip(p,EquipmentSlot.CHEST,stack); }
            case "wreath", "emoji_helmet" -> { return equip(p,EquipmentSlot.HEAD,stack); }
            case "passbook" -> { return transfer(p, stack); }
            case "pocket_watch" -> {
                int seconds = Math.max(0, GameTimeComponent.KEY.get(world).getTime()/20);
                p.sendMessage(Text.literal(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60)),true);
                p.getItemCooldownManager().set(stack.getItem(),1200);
                return true;
            }
            case "area_map" -> {
                var area=dev.caecorthus.sparkdlc.mapedit.MapEditConfig.playArea(
                    dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService.configuration(p.getServerWorld()));
                if (area == null) return false;
                var center=area.getCenter();
                var map=FilledMapItem.createMap(world,(int)center.x,(int)center.z,(byte)1,true,false);
                map.set(DataComponentTypes.CUSTOM_NAME,stack.getName());
                p.setStackInHand(hand,map);
                return true;
            }
            case "flare" -> {
                var hit=p.raycast(14,1,false);
                var point=hit.getPos().subtract(p.getRotationVec(1).multiply(.2));
                var pos=BlockPos.ofFloored(point);
                if (!world.isChunkLoaded(pos) || !world.isAir(pos) || !world.isInBuildLimit(pos)) return false;
                if (!world.setBlockState(pos,Blocks.LIGHT.getDefaultState())) return false;
                lights.put(pos,now+200);
            }
            case "once_revolver" -> {
                // Wathe's revolver only fires from the client, so the scene item becomes a marked native
                // revolver that shoots through Wathe's own path and is taken away after its one shot.
                // Wathe 左轮只能由客户端开火，因此场景物品换成带标记的原生左轮，走 Wathe 自身开枪流程，开一枪后收回。
                if (p.getItemCooldownManager().isCoolingDown(WatheItems.REVOLVER)) return false;
                var nativeStack = WatheItems.REVOLVER.getDefaultStack();
                var data = new net.minecraft.nbt.NbtCompound();
                data.putBoolean(ONCE_REVOLVER, true);
                nativeStack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
                stack.decrement(1);
                if (stack.isEmpty()) p.setStackInHand(hand, nativeStack);
                else p.getInventory().offerOrDrop(nativeStack);
                return true;
            }
            default -> { return false; }
        }
        p.getItemCooldownManager().set(stack.getItem(),10);
        stack.decrement(1);
        return true;
    }

    void tick(List<ServerPlayerEntity> players) {
        long now = world.getTime();
        lights.entrySet().removeIf(entry -> entry.getValue() <= now && extinguish(entry.getKey()));
        for (var p : players) {
            if (p.getItemCooldownManager().isCoolingDown(WatheItems.REVOLVER)) spendOnceRevolvers(p);
            var mood = moods.get(p.getUuid());
            if (mood != null) {
                var life = PlayerMoodComponent.KEY.get(p);
                float value = life.getMood();
                if (value < mood.last && (now < mood.freezeUntil || now < mood.halfUntil)) {
                    recover(p,(mood.last-value)*(now < mood.freezeUntil?1F:.5F));
                }
                if (now < mood.recoverUntil && now%20 == 0) recover(p,.025F);
                mood.last = life.getMood();
            }
            if (now%5 != 0) continue;
            var chest = p.getEquippedStack(EquipmentSlot.CHEST);
            if (SceneItems.is(chest,"jetpack") && p.isSneaking()) {
                effect(p, StatusEffects.LEVITATION, 6, 1);
                if (now%20 == 0) chest.damage(1,p,EquipmentSlot.CHEST);
            }
            if (now%20 == 0 && SceneItems.is(p.getEquippedStack(EquipmentSlot.HEAD),"wreath")) recover(p,.01F);
            if (now%40 == 0 && p.getInventory().main.stream().anyMatch(s -> SceneItems.is(s,"talisman"))) recover(p,.01F);
            if (p.getInventory().main.stream().anyMatch(s -> SceneItems.is(s,"magnet"))) {
                for (var drop : world.getEntitiesByClass(ItemEntity.class,p.getBoundingBox().expand(8),
                        entity -> entity.isAlive() && entity.squaredDistanceTo(p) <= 64 && !entity.cannotPickup())) {
                    drop.setVelocity(p.getPos().add(0,.35,0).subtract(drop.getPos()).normalize().multiply(.45));
                    drop.velocityModified = true;
                }
            }
        }
    }

    /** A shot puts the revolver on cooldown; the one-shot copies are then gone. / 开枪令左轮进入冷却，一次性左轮随即收回。 */
    private static void spendOnceRevolvers(ServerPlayerEntity p) {
        var inventory = p.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            var held = inventory.getStack(slot);
            if (held.isOf(WatheItems.REVOLVER) && held.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT)
                    .copyNbt().getBoolean(ONCE_REVOLVER)) inventory.setStack(slot, ItemStack.EMPTY);
        }
    }

    private boolean extinguish(BlockPos pos) {
        if (!world.isChunkLoaded(pos)) return false;
        if (world.getBlockState(pos).isOf(Blocks.LIGHT)) world.removeBlock(pos,false);
        return true;
    }

    void close() {
        lights.keySet().forEach(this::extinguish);
        lights.clear();
        deposits.clear();
        moods.clear();
    }
}
