package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianBerserkService;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherCatchPity;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopAbilityComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerLoadoutService;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentProvider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * One living player's state at the instant the Lone Walker came back, ported from StarRailExpress'
 * {@code PlayerStatsBeforeRefugee} plus the part of its {@code TimeRewind} that rewinds Cardinal Components. The
 * Moment's rewind puts it back: the player's whole component container (so most role data rewinds), then the explicit
 * fields: where they stood and looked, what they carried, money, mood, health, food, status effects, traits and role.
 * 孤行者归来那一刻某名存活玩家的状态，移植自 StarRailExpress 的 {@code PlayerStatsBeforeRefugee}，并加上其 {@code TimeRewind}
 * 中回溯 Cardinal 组件的部分。时刻回溯时把它放回去：先是玩家整个组件容器（因此大部分职业数据都会回溯），再是显式字段：
 * 站位与朝向、携带物品、金币、理智、生命、饱食、状态效果、词条与身份。
 *
 * @param pos          feet position / 脚底坐标
 * @param yaw          body yaw / 身体朝向
 * @param pitch        head pitch / 视角俯仰
 * @param inventory    deep copy of every inventory slot (hotbar, main, armour, off hand) / 所有背包槽位的深拷贝
 * @param money        Wathe wallet / Wathe 钱包
 * @param mood         Wathe mood / Wathe 理智
 * @param health       vanilla health / 原版生命值
 * @param foodLevel    hunger bar / 饥饿值
 * @param effects      copies of every status effect, shield layers included (NoellesRoles' whiskey shield is an effect)
 *                     / 所有状态效果的拷贝，包括护盾层（NoellesRoles 的威士忌护盾是状态效果）
 * @param role         Wathe role / Wathe 身份
 * @param activeTraits active trait ids / 生效词条 id
 * @param revealedTraits trait ids revealed to the owner / 已向本人揭示的词条 id
 * @param components   the NBT of every rewound player component, by key / 每个回溯的玩家组件的 NBT，按键存放
 * @param fisherDryCasts the Angler bait pity count, kept outside components: a rewind that gives back the bait gives
 *                     back the count / 钓鱼保底计数，不在组件中：回溯退回鱼饵时也退回计数
 * @param corruptCopTasks runtime-only task progress toward keyed sight / 仅在运行时记录的黑警透视解锁进度
 */
public record PlayerStatsBeforeRefugee(Vec3d pos, float yaw, float pitch, List<ItemStack> inventory, int money,
                                       float mood, float health, int foodLevel, List<StatusEffectInstance> effects,
                                       @Nullable Role role, List<Identifier> activeTraits,
                                       List<Identifier> revealedTraits,
                                       SparkTraitsApi.LastStandSnapshot lastStand, Consumer<ServerPlayerEntity> depression,
                                       Map<ComponentKey<?>, NbtCompound> components, int fisherDryCasts,
                                       int corruptCopTasks, boolean dueling) {

    /**
     * Whether a player component is rewound by replaying its NBT. Left out on purpose:
     * <ul>
     *     <li>the trait list: its NBT resets the traits' runtime flags, so the traits are put back through
     *     {@code SparkTraitsApi.restoreActiveTraitsForRuntime} instead (see {@link SparkTraitsApi#isTraitPlayerComponent});</li>
     *     <li>Rival Blades: reading empty NBT clears live shields and clocks while the world duel keeps running;</li>
     *     <li>the Black Raven's crow form: it is bound to a crow entity the rewind does not bring back, so a form that
     *     started or ended during the Moment keeps its current, consistent state.</li>
     * </ul>
     * 玩家组件是否通过回放 NBT 回溯。有意排除：
     * <ul>
     *     <li>词条列表：其 NBT 会重置词条的运行时标记，因此改为经 {@code SparkTraitsApi.restoreActiveTraitsForRuntime} 恢复；</li>
     *     <li>对立双刃：世界里的决斗仍在继续，读取空存档却会清掉护盾和计时；</li>
     *     <li>黑羽鸦的鸦形态：它绑定一只回溯不会带回的乌鸦实体，因此时刻中开始或结束的形态保持当前一致的状态。</li>
     * </ul>
     */
    static boolean isRewound(ComponentKey<?> key) {
        return !SparkTraitsApi.isTraitPlayerComponent(key) && key != BlackRavenCrowPlayerComponent.KEY
                && key != RivalBladesPlayerComponent.KEY;
    }

    /**
     * The same snapshot with another place and look: for a player whose own body was not where they stood when the
     * Moment opened (the Sack Ghost roaming its realm is put back at its lying body).
     * 同一份快照，换一个位置与朝向：用于时刻开启时本人身体并不在其所站之处的玩家（在里世界中游荡的布袋鬼会被放回其躺卧的本体处）。
     */
    public PlayerStatsBeforeRefugee standingAt(Vec3d pos, float yaw, float pitch) {
        return new PlayerStatsBeforeRefugee(pos, yaw, pitch, inventory, money, mood, health, foodLevel, effects, role,
                activeTraits, revealedTraits, lastStand, depression, components, fisherDryCasts, corruptCopTasks, dueling);
    }

    /** Capture one living player. / 拍下一名存活玩家的状态。 */
    public static PlayerStatsBeforeRefugee capture(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> stacks = new ArrayList<>(inventory.size());
        for (int slot = 0; slot < inventory.size(); slot++) {
            stacks.add(inventory.getStack(slot).copy());
        }
        List<StatusEffectInstance> effects = new ArrayList<>();
        for (StatusEffectInstance effect : player.getStatusEffects()) {
            effects.add(new StatusEffectInstance(effect));
        }
        RegistryWrapper.WrapperLookup lookup = player.getRegistryManager();
        Map<ComponentKey<?>, NbtCompound> components = new LinkedHashMap<>();
        for (ComponentKey<?> key : ((ComponentProvider) player).getComponentContainer().keys()) {
            if (!isRewound(key)) {
                continue;
            }
            try {
                Component component = key.get(player);
                NbtCompound data = new NbtCompound();
                component.writeToNbt(data, lookup);
                components.put(key, data);
            } catch (RuntimeException exception) {
                // One component that cannot be written must not cost the whole snapshot; it simply is not rewound.
                // 某个组件写不出来不能毁掉整份快照；它只是不被回溯。
                SparkDLC.LOGGER.warn("Lone Walker rewind: could not capture {} of {}", key.getId(),
                        player.getGameProfile().getName(), exception);
            }
        }
        return new PlayerStatsBeforeRefugee(
                player.getPos(),
                player.getYaw(),
                player.getPitch(),
                stacks,
                PlayerShopComponent.KEY.get(player).getBalance(),
                PlayerMoodComponent.KEY.get(player).getMood(),
                player.getHealth(),
                player.getHungerManager().getFoodLevel(),
                effects,
                GameWorldComponent.KEY.get(player.getWorld()).getRole(player),
                List.copyOf(SparkTraitsApi.getActiveTraitIds(player)),
                List.copyOf(SparkTraitsApi.getRevealedTraitIds(player)),
                SparkTraitsApi.captureLastStand(player),
                SparkTraitsApi.captureDepression(player),
                components,
                FisherCatchPity.dryCasts(player.getUuid()),
                CorruptCopAbilityComponent.KEY.get(player).completedTasks(),
                RivalDuelWorldComponent.isDueling(player));
    }

    /**
     * Put the player back as captured. The caller has already made a dead player alive again (the house revival) and
     * put the role back; this replays the components first, then the explicit fields over them, and syncs every
     * component only once everything is written, so no client sees a half-rewound player.
     * 把玩家放回拍下时的样子。调用方已让死去的玩家复活（统一复活流程）并放回身份；这里先回放组件，再用显式字段覆盖，最后在
     * 全部写完后才同步每个组件，客户端不会看到回溯到一半的玩家。
     */
    public void restore(ServerPlayerEntity player) {
        depression.accept(player);
        RegistryWrapper.WrapperLookup lookup = player.getRegistryManager();
        List<ComponentKey<?>> restored = new ArrayList<>();
        for (Map.Entry<ComponentKey<?>, NbtCompound> entry : components.entrySet()) {
            ComponentKey<?> key = entry.getKey();
            if (!key.isProvidedBy(player)) {
                continue;
            }
            try {
                key.get(player).readFromNbt(entry.getValue().copy(), lookup);
                restored.add(key);
            } catch (RuntimeException exception) {
                SparkDLC.LOGGER.warn("Lone Walker rewind: could not restore {} of {}", key.getId(),
                        player.getGameProfile().getName(), exception);
            }
        }

        // Traits before the inventory and the wallet: a trait's own assignment hook may hand out items or money, and
        // the snapshot must win over them. / 词条先于物品与钱包：词条自身的分配钩子可能发放物品或金币，快照必须覆盖它们。
        SparkTraitsApi.restoreActiveTraitsForRuntime(player, activeTraits, revealedTraits);
        lastStand.restore(player);

        player.stopRiding();
        player.stopFallFlying();
        player.setSwimming(false);
        player.setSneaking(false);
        player.extinguish();
        player.fallDistance = 0.0F;
        player.setVelocity(Vec3d.ZERO);
        player.velocityModified = true;
        player.teleport(player.getServerWorld(), pos.x, pos.y, pos.z, Set.of(), yaw, pitch);

        PlayerInventory playerInventory = player.getInventory();
        playerInventory.clear();
        player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
        player.playerScreenHandler.setCursorStack(ItemStack.EMPTY);
        for (int slot = 0; slot < inventory.size() && slot < playerInventory.size(); slot++) {
            playerInventory.setStack(slot, inventory.get(slot).copy());
        }
        playerInventory.markDirty();
        player.currentScreenHandler.sendContentUpdates();

        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        shop.setBalance(money);
        PlayerMoodComponent.KEY.get(player).setMood(mood);
        player.clearStatusEffects();
        for (StatusEffectInstance effect : effects) {
            player.addStatusEffect(new StatusEffectInstance(effect));
        }
        BarbarianBerserkService.resume(player);
        CorruptCopAbilityComponent.KEY.get(player).restoreTaskProgress(corruptCopTasks);
        SpecterSecondSkillComponent.KEY.get(player).reconcileAfterRewind();
        TimeStealerLoadoutService.reconcileAfterRewind(player);
        player.setHealth(Math.max(1.0F, Math.min(player.getMaxHealth(), health)));
        player.getHungerManager().setFoodLevel(foodLevel);
        FisherCatchPity.restore(player.getUuid(), fisherDryCasts);
        player.setAir(player.getMaxAir());

        for (ComponentKey<?> key : restored) {
            try {
                key.sync(player);
            } catch (RuntimeException exception) {
                SparkDLC.LOGGER.warn("Lone Walker rewind: could not sync {} of {}", key.getId(),
                        player.getGameProfile().getName(), exception);
            }
        }
        shop.sync();
    }
}
