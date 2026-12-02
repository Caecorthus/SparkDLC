package dev.caecorthus.sparkdlc.role.killer.hunter;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.ExoskeletonRules;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistEffects;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistPlayerComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * Independent owner-private state for Hunter traps, trap injuries, and exact trap-poison attribution.
 * 猎人捕兽夹、夹伤与精确毒源归属的独立组件；同步数据只发给玩家本人。
 */
public final class HunterPlayerComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<HunterPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("hunter"),
            HunterPlayerComponent.class
    );
    private static final Identifier FRACTURE_SPEED_MODIFIER_ID = SparkDLC.id("fracture_speed");

    private final PlayerEntity player;
    private final HunterInjuryState injury = new HunterInjuryState();
    private final List<UUID> ownedTrapUuids = new ArrayList<>();
    private @Nullable Identifier activePoisonSource;
    private @Nullable HunterPoisonAttribution trapPoisonAttribution;
    private long lastTrapTick = -1L;
    private @Nullable UUID lastTrapPlacerUuid;
    private int appliedFractureLayers = -1;

    public HunterPlayerComponent(PlayerEntity player) {
        this.player = player;
    }

    /**
     * The injury of a trap catch: the root, then the fracture, which an active Bone Setting absorbs (and is spent on).
     * With health mode off (or for a player the body pool does not cover) the fracture is one more layer, as it always
     * was. With health mode on (owner 2026-12-01) no layer is added, so neither the layer slow nor the layer sprint
     * lock applies; instead {@link HunterTrapLegInjury} fractures one leg and the foot on its side and deals them
     * {@link HunterRules#TRAP_LEG_DAMAGE_POINTS} and {@link HunterRules#TRAP_FOOT_DAMAGE_POINTS}; Bone Setting then
     * absorbs both fractures (one catch, one decision), the damage still lands.
     * 被捕兽夹夹住的伤害：先禁锢，再骨折，生效中的正骨会吸收骨折（并被消耗）。血量模式关闭时（或部位血量池不覆盖该玩家时），
     * 骨折照旧是再加一层。血量模式开启时（所有者 2026-12-01）不加骨折层，因此骨折层的减速与禁止疾跑都不生效；改由
     * {@link HunterTrapLegInjury} 让一条腿及其同侧的脚骨折，并分别造成 {@link HunterRules#TRAP_LEG_DAMAGE_POINTS} 与
     * {@link HunterRules#TRAP_FOOT_DAMAGE_POINTS} 点伤害；此时正骨吸收这两处骨折（一次夹住，一次判定），伤害照常落下。
     */
    public HunterInjuryState.FractureApplication applyTrapInjury() {
        injury.rootFor(HunterRules.TRAP_ROOT_TICKS);
        boolean boneSetting = player.hasStatusEffect(OrthopedistEffects.boneSetting());
        if (boneSetting) {
            player.removeStatusEffect(OrthopedistEffects.boneSetting());
        }
        HunterInjuryState.FractureApplication application;
        if (player instanceof ServerPlayerEntity serverPlayer && BodyDamageService.applies(serverPlayer)) {
            HunterTrapLegInjury.apply(serverPlayer, !boneSetting, player.getRandom().nextBoolean());
            application = boneSetting
                    ? HunterInjuryState.FractureApplication.CONSUMED_BONE_SETTING
                    : HunterInjuryState.FractureApplication.ADDED;
        } else if (boneSetting) {
            application = injury.addFractureLayerWithBoneSetting(HunterRules.FRACTURE_LAYER_TICKS);
        } else {
            application = injury.addFractureLayer(HunterRules.FRACTURE_LAYER_TICKS);
        }
        refreshFractureState();
        sync();
        return application;
    }

    /**
     * The trap's root alone, for {@code ticks}: the player cannot move but can still look and act. No fracture layer is
     * added and Bone Setting is not consumed; a longer root already running is kept. Used by another role's effect (the
     * Saint's gunshot), so it is no trap catch and marks none.
     * 仅施加捕兽夹的禁锢，持续 {@code ticks} 刻：玩家无法移动，但仍可转动视角与操作。不添加骨折层，也不消耗正骨；已有更长的
     * 禁锢时保留更长的。供其他职业的效果使用（圣徒的枪击），因此不算被夹住，也不记录夹住。
     */
    public void applyRoot(int ticks) {
        injury.rootFor(ticks);
        sync();
    }

    /** Marks the moment this player was caught by a trap and who placed it, for the placer's kill-reward window.
     * 记录该玩家被夹住的时刻与放置者，用于放置者的击杀奖励时间窗。 */
    public void markTrapped(long tick, @Nullable UUID placerUuid) {
        lastTrapTick = tick;
        lastTrapPlacerUuid = placerUuid;
    }

    /** Whether the last trap catch happened less than {@code windowTicks} ago. / 上次被夹住是否发生在窗口之内。 */
    public boolean wasCaughtByTrapWithin(long currentTick, int windowTicks) {
        return lastTrapTick >= 0L && currentTick - lastTrapTick < windowTicks;
    }

    /** The placer credited for the last trap catch, else null. / 上次夹住所记的放置者，否则为 null。 */
    @Nullable
    public UUID getLastTrapPlacerUuid() {
        return lastTrapPlacerUuid;
    }

    /** Forgets the last trap catch once its reward window has been settled. / 奖励时间窗结算后清除上次夹住的记录。 */
    public void clearTrapCatch() {
        lastTrapTick = -1L;
        lastTrapPlacerUuid = null;
    }

    public boolean healOneFractureLayer() {
        if (!injury.healOneFractureLayer()) {
            return false;
        }
        refreshFractureState();
        sync();
        return true;
    }

    public boolean isRooted() {
        return injury.rootTicks() > 0;
    }

    public int getFractureLayers() {
        return injury.fractureLayers();
    }

    public void registerTrap(UUID trapUuid) {
        if (!ownedTrapUuids.contains(trapUuid)) {
            ownedTrapUuids.add(trapUuid);
        }
    }

    public void unregisterTrap(UUID trapUuid) {
        ownedTrapUuids.remove(trapUuid);
    }

    /** Returns and forgets the oldest traps until one new placement fits the two-trap cap. */
    public List<UUID> removeOldestTrapsAtCapacity() {
        List<UUID> removed = new ArrayList<>();
        while (ownedTrapUuids.size() >= HunterRules.MAX_OWNED_TRAPS) {
            removed.add(ownedTrapUuids.removeFirst());
        }
        return removed;
    }

    public void onAcceptedPoisonApplication(@Nullable Identifier source) {
        activePoisonSource = source;
        if (!HunterTrapEntity.POISON_SOURCE.equals(source)) {
            trapPoisonAttribution = null;
        }
    }

    public void setTrapPoisonAttribution(
            @Nullable UUID placerUuid,
            @Nullable UUID poisonerUuid,
            long appliedAtTick,
            int poisonTicks
    ) {
        if (!HunterTrapEntity.POISON_SOURCE.equals(activePoisonSource)) {
            trapPoisonAttribution = null;
            return;
        }
        trapPoisonAttribution = HunterPoisonAttribution.forTrap(
                placerUuid,
                poisonerUuid,
                appliedAtTick,
                poisonTicks
        );
    }

    public boolean hasConfirmedTrapPoisonDeath(long currentTick, @Nullable UUID livePoisonerUuid) {
        return HunterTrapEntity.POISON_SOURCE.equals(activePoisonSource)
                && trapPoisonAttribution != null
                && trapPoisonAttribution.matchesConfirmedPoisonDeath(true, currentTick, livePoisonerUuid);
    }

    @Nullable
    public HunterPoisonAttribution getTrapPoisonAttribution() {
        return trapPoisonAttribution;
    }

    public void clearPoisonAttribution() {
        activePoisonSource = null;
        trapPoisonAttribution = null;
    }

    public void reset() {
        injury.clear();
        ownedTrapUuids.clear();
        clearPoisonAttribution();
        clearFractureState();
        clearTrapCatch();
        sync();
    }

    @Override
    public void serverTick() {
        if (injury.rootTicks() == 0 && injury.fractureLayers() == 0) {
            // No injury: the injury tick is a no-op and nothing syncs, so only the leftover cleanup and the poison
            // check remain. / 无伤：伤害计时为空操作且不同步，只剩残留清理与中毒检查。
            clearFractureStateIfApplied();
            clearStalePoisonAttribution();
            return;
        }
        boolean rootWasActive = injury.rootTicks() > 0;
        // An Exoskeleton wearer's fractures run down at double speed (owner 2026-11-28); the layer count is read every
        // tick, so a fitting or a removal takes effect on the time that is left. The root is not shortened.
        // 外骨骼穿戴者的骨折以两倍速度消退（所有者 2026-11-28）；层数每刻读取，因此装上或卸下都只影响剩余时间。禁锢不会缩短。
        HunterInjuryState.TickResult tickResult = injury.tick(ExoskeletonRules.fractureTickStep(
                OrthopedistPlayerComponent.KEY.get(player).getExoskeletonLayers()
        ));
        boolean injuryActive = rootWasActive || injury.fractureLayers() > 0;

        if (rootWasActive) {
            player.setVelocity(Vec3d.ZERO);
            player.velocityModified = true;
        }
        if (injuryActive) {
            lockSprintAndStamina();
        }
        refreshFractureState();
        clearStalePoisonAttribution();

        if (tickResult.fractureExpired()
                || rootWasActive && injury.rootTicks() == 0
                || player.age % 20 == 0 && injuryActive) {
            sync();
        }
    }

    private void clearStalePoisonAttribution() {
        if (trapPoisonAttribution == null) {
            return;
        }
        PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(player);
        if (poison.poisonTicks < 0 || poison.poisoner == null) {
            clearPoisonAttribution();
        }
    }

    /**
     * {@link #clearFractureState} for a player without layers. The speed modifier is only ever added together with a
     * positive {@code appliedFractureLayers} and removed when it returns to 0 (-1 = unknown after a load), so at 0 only
     * a fracture effect from elsewhere can be left to remove.
     * 无骨折层玩家的 {@link #clearFractureState}。减速修饰符只会在 {@code appliedFractureLayers} 为正时添加，并在其归 0 时移除
     * （-1 表示读档后未知），因此为 0 时只可能残留来自别处的骨折效果。
     */
    private void clearFractureStateIfApplied() {
        if (appliedFractureLayers != 0 || player.hasStatusEffect(HunterEffects.fracture())) {
            clearFractureState();
        }
    }

    private void lockSprintAndStamina() {
        player.setSprinting(false);
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        if (stamina.isInfiniteStamina()) {
            return;
        }
        boolean changed = false;
        if (stamina.getSprintingTicks() != 0.0F) {
            stamina.setSprintingTicks(0.0F);
            changed = true;
        }
        if (!stamina.isExhausted()) {
            stamina.setExhausted(true);
            changed = true;
        }
        if (changed) {
            stamina.sync();
        }
    }

    private void refreshFractureState() {
        int layers = injury.fractureLayers();
        if (layers <= 0) {
            clearFractureState();
            return;
        }
        player.addStatusEffect(new StatusEffectInstance(
                HunterEffects.fracture(),
                10,
                layers - 1,
                false,
                true,
                true
        ));
        if (layers != appliedFractureLayers) {
            applyFractureSpeedModifier(layers);
            appliedFractureLayers = layers;
        }
    }

    private void applyFractureSpeedModifier(int layers) {
        var movementSpeed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (movementSpeed == null) {
            return;
        }
        movementSpeed.removeModifier(FRACTURE_SPEED_MODIFIER_ID);
        movementSpeed.addPersistentModifier(new EntityAttributeModifier(
                FRACTURE_SPEED_MODIFIER_ID,
                -HunterRules.SLOW_PER_FRACTURE_LAYER * layers,
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        ));
    }

    private void clearFractureState() {
        if (player.hasStatusEffect(HunterEffects.fracture())) {
            player.removeStatusEffect(HunterEffects.fracture());
        }
        var movementSpeed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (movementSpeed != null) {
            movementSpeed.removeModifier(FRACTURE_SPEED_MODIFIER_ID);
        }
        appliedFractureLayers = 0;
    }

    private void sync() {
        if (!player.getWorld().isClient) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(injury.rootTicks());
        buf.writeVarInt(injury.fractureLayers());
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        injury.restoreRootTicks(buf.readVarInt());
        int layers = Math.min(buf.readVarInt(), HunterRules.MAX_FRACTURE_LAYERS);
        List<Integer> timers = new ArrayList<>(layers);
        for (int index = 0; index < layers; index++) {
            timers.add(HunterRules.FRACTURE_LAYER_TICKS);
        }
        injury.restoreFractureTimers(timers);
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tag.putInt("RootTicks", injury.rootTicks());
        tag.put("FractureTimers", intList(injury.fractureTimers()));
        tag.put("OwnedTraps", uuidList(ownedTrapUuids));
        if (activePoisonSource != null) {
            tag.putString("ActivePoisonSource", activePoisonSource.toString());
        }
        if (trapPoisonAttribution != null) {
            if (trapPoisonAttribution.placerUuid() != null) {
                tag.putUuid("TrapPoisonPlacer", trapPoisonAttribution.placerUuid());
            }
            if (trapPoisonAttribution.poisonerUuid() != null) {
                tag.putUuid("TrapPoisoner", trapPoisonAttribution.poisonerUuid());
            }
            tag.putLong("TrapPoisonExpiry", trapPoisonAttribution.expectedExpiryTick());
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        injury.restoreRootTicks(tag.getInt("RootTicks"));
        injury.restoreFractureTimers(readIntList(tag.getList("FractureTimers", NbtElement.INT_TYPE)));
        ownedTrapUuids.clear();
        ownedTrapUuids.addAll(readUuidList(tag.getList("OwnedTraps", NbtElement.STRING_TYPE)));
        activePoisonSource = Identifier.tryParse(tag.getString("ActivePoisonSource"));
        if (tag.contains("TrapPoisonExpiry")) {
            trapPoisonAttribution = new HunterPoisonAttribution(
                    tag.containsUuid("TrapPoisonPlacer") ? tag.getUuid("TrapPoisonPlacer") : null,
                    tag.containsUuid("TrapPoisoner") ? tag.getUuid("TrapPoisoner") : null,
                    tag.getLong("TrapPoisonExpiry")
            );
        } else {
            trapPoisonAttribution = null;
        }
        appliedFractureLayers = -1;
    }

    private static NbtList intList(List<Integer> values) {
        NbtList list = new NbtList();
        values.forEach(value -> list.add(net.minecraft.nbt.NbtInt.of(value)));
        return list;
    }

    private static List<Integer> readIntList(NbtList list) {
        List<Integer> values = new ArrayList<>(list.size());
        for (int index = 0; index < list.size(); index++) {
            values.add(list.getInt(index));
        }
        return values;
    }

    private static NbtList uuidList(List<UUID> uuids) {
        NbtList list = new NbtList();
        uuids.stream().map(UUID::toString).map(NbtString::of).forEach(list::add);
        return list;
    }

    private static List<UUID> readUuidList(NbtList list) {
        List<UUID> uuids = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            try {
                uuids.add(UUID.fromString(list.getString(index)));
            } catch (IllegalArgumentException ignored) {
                // Malformed stale ownership data must not block a world load.
                // 损坏的旧捕兽夹归属数据不能阻止世界加载。
            }
        }
        return uuids;
    }
}
