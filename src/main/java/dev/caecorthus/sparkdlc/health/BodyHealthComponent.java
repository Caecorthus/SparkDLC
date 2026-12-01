package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.Set;

/**
 * Stable CCA contract {@code sparkdlc:body_health} (NEVER_COPY): the health of each {@link BodyPart} of its owner,
 * {@code 0..part.maxHealth()}, every part full by default. Server-authoritative and synced only to its owner, whose
 * HUD draws it; the client never predicts it and clamps what it receives. NBT keeps the values across a mid-round
 * relog (one PascalCase key per part, written only while the part is damaged; a missing key reads as full health);
 * Wathe's {@code ResetPlayer} restores every part ({@link BodyHealthService}). Storage only: the arithmetic of a hit
 * is {@link BodyDamageRules}, what deals damage and kills is {@link BodyDamageService}, and which part a hit lands on
 * is answered by {@code health.hitbox}. The values are kept whether or not {@link HealthModeComponent} is on.
 *
 * <p>Sync packet: one VarInt per part, in {@link BodyPart} declaration order.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:body_health}（NEVER_COPY）：拥有者每个 {@link BodyPart} 的血量，范围
 * {@code 0..part.maxHealth()}，默认全部满血。服务端权威，只同步给本人，由本人 HUD 绘制；客户端从不预测，并对收到的值限幅。
 * NBT 使数值在局中重新登录后保留（每个部位一个 PascalCase 键，仅在该部位受损时写出；缺失的键按满血读取）；Wathe 的
 * {@code ResetPlayer} 会恢复全部部位（{@link BodyHealthService}）。这里只负责存储：一次受击的算术在 {@link BodyDamageRules}，造成伤害与击杀的是
 * {@link BodyDamageService}，命中落在哪个部位由 {@code health.hitbox} 回答。无论 {@link HealthModeComponent} 是否开启都保留数值。
 *
 * <p>同步包：按 {@link BodyPart} 的声明顺序，每个部位一个 VarInt。</p>
 */
public final class BodyHealthComponent implements AutoSyncedComponent {
    public static final ComponentKey<BodyHealthComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("body_health"), BodyHealthComponent.class);
    static final String HEAD_KEY = "Head";
    static final String CHEST_KEY = "Chest";
    static final String ABDOMEN_KEY = "Abdomen";
    static final String LEFT_ARM_KEY = "LeftArm";
    static final String RIGHT_ARM_KEY = "RightArm";
    static final String LEFT_LEG_KEY = "LeftLeg";
    static final String RIGHT_LEG_KEY = "RightLeg";

    private static final BodyPart[] PARTS = BodyPart.values();

    private final PlayerEntity player;
    /** Indexed by {@link BodyPart#ordinal()}. / 以 {@link BodyPart#ordinal()} 为下标。 */
    private final int[] health = new int[PARTS.length];

    public BodyHealthComponent(PlayerEntity player) {
        this.player = player;
        for (BodyPart part : PARTS) {
            health[part.ordinal()] = part.maxHealth();
        }
    }

    public int health(BodyPart part) {
        return health[part.ordinal()];
    }

    /** Sum of every part's current health, {@code 0..}{@link BodyHealthRules#TOTAL_MAX}. / 所有部位当前血量之和。 */
    public int totalHealth() {
        int total = 0;
        for (int value : health) {
            total += value;
        }
        return total;
    }

    /**
     * Server only: sets one part (clamped to its range) and syncs a change.
     * 仅服务端：设置一个部位的血量（限制在其范围内），有变化时同步。
     */
    public void setHealth(BodyPart part, int value) {
        int next = BodyHealthRules.clamp(part, value);
        if (next != health[part.ordinal()]) {
            health[part.ordinal()] = next;
            sync();
        }
    }

    /**
     * Server only: every part back to its maximum, with one sync if anything changed.
     * 仅服务端：所有部位恢复到上限，有变化时只同步一次。
     */
    public void restoreAll() {
        boolean changed = false;
        for (BodyPart part : PARTS) {
            if (health[part.ordinal()] != part.maxHealth()) {
                health[part.ordinal()] = part.maxHealth();
                changed = true;
            }
        }
        if (changed) {
            sync();
        }
    }

    /**
     * Every part's health right now, indexed by {@link BodyPart#ordinal()}; a copy. What a hit is rolled back to
     * when its kill is taken back ({@link BodyDamageService#land}).
     * 此刻每个部位的血量，以 {@link BodyPart#ordinal()} 为下标；返回副本。击杀被取消时，受击即回滚到这个状态
     * （{@link BodyDamageService#land}）。
     */
    public int[] snapshot() {
        return health.clone();
    }

    /**
     * Server only: every part set to {@code values} (indexed by {@link BodyPart#ordinal()}, each clamped to its
     * range), with one sync if anything changed.
     * 仅服务端：把每个部位设为 {@code values} 中的值（以 {@link BodyPart#ordinal()} 为下标，各自限制在其范围内），有变化时只
     * 同步一次。
     */
    public void restore(int[] values) {
        boolean changed = false;
        for (BodyPart part : PARTS) {
            int next = BodyHealthRules.clamp(part, values[part.ordinal()]);
            if (next != health[part.ordinal()]) {
                health[part.ordinal()] = next;
                changed = true;
            }
        }
        if (changed) {
            sync();
        }
    }

    /** Whether a vital part is at zero ({@link BodyDamageRules#isLethal}). / 是否有要害部位归零（{@link BodyDamageRules#isLethal}）。 */
    public boolean isLethal() {
        return BodyDamageRules.isLethal(health);
    }

    /**
     * Deals {@code damage} to {@code targets} by {@link BodyDamageRules#apply} with one sync, and returns whether the
     * pool is lethal afterwards ({@link BodyDamageRules#isLethal}), which it also is when it already was. Storage
     * only: killing is {@link BodyDamageService}'s part.
     * 按 {@link BodyDamageRules#apply} 对 {@code targets} 造成 {@code damage} 点伤害，只同步一次，并返回之后血量池是否处于
     * 致死状态（{@link BodyDamageRules#isLethal}）；此前已是致死状态时同样返回 true。仅负责存储：击杀由
     * {@link BodyDamageService} 负责。
     */
    public boolean damage(Set<BodyPart> targets, int damage) {
        if (BodyDamageRules.apply(health, targets, damage) > 0) {
            sync();
        }
        return BodyDamageRules.isLethal(health);
    }

    /**
     * {@link #damage(Set, int)} through armour: each target's share is multiplied by its {@code passThrough} factor
     * (indexed by {@link BodyPart#ordinal()}, 1 = no armour) before the part absorbs it
     * ({@link BodyDamageRules#apply(int[], Set, int, float[])}). Storage only: which piece gives which factor, and
     * its wear, are {@link BodyDamageService}'s part.
     * 带护甲的 {@link #damage(Set, int)}：每个目标部位的份额先乘以其 {@code passThrough} 穿透系数（以
     * {@link BodyPart#ordinal()} 为下标，1 表示无护甲）再由该部位吸收（{@link BodyDamageRules#apply(int[], Set, int, float[])}）。
     * 仅负责存储：哪件穿戴物给出哪个系数、以及它的损耗，由 {@link BodyDamageService} 负责。
     */
    public boolean damage(Set<BodyPart> targets, int damage, float[] passThrough) {
        if (BodyDamageRules.apply(health, targets, damage, passThrough) > 0) {
            sync();
        }
        return BodyDamageRules.isLethal(health);
    }

    /**
     * A hit that lands its own amount on each part ({@link BodyDamageRules#applyEach(int[], int[], float[])};
     * {@code damage} and {@code passThrough} indexed by {@link BodyPart#ordinal()}), with one sync; returns whether
     * the pool is lethal afterwards. Storage only, like {@link #damage(Set, int, float[])}.
     * 每个部位各自承受一个数值的一击（{@link BodyDamageRules#applyEach(int[], int[], float[])}；{@code damage} 与
     * {@code passThrough} 以 {@link BodyPart#ordinal()} 为下标），只同步一次；返回之后血量池是否处于致死状态。与
     * {@link #damage(Set, int, float[])} 一样仅负责存储。
     */
    public boolean damageEach(int[] damage, float[] passThrough) {
        if (BodyDamageRules.applyEach(health, damage, passThrough) > 0) {
            sync();
        }
        return BodyDamageRules.isLethal(health);
    }

    /**
     * Contained damage ({@link BodyDamageRules#applyContained}: each part its own points, down to zero, nothing
     * overflows, no armour; {@code damage} indexed by {@link BodyPart#ordinal()}), with one sync; returns whether the
     * pool is lethal afterwards. Storage only, like {@link #damage(Set, int)}.
     * 受限伤害（{@link BodyDamageRules#applyContained}：每个部位各扣自己的点数、扣到零为止、不溢出、不计护甲；{@code damage}
     * 以 {@link BodyPart#ordinal()} 为下标），只同步一次；返回之后血量池是否处于致死状态。与 {@link #damage(Set, int)} 一样仅负责存储。
     */
    public boolean damageContained(int[] damage) {
        if (BodyDamageRules.applyContained(health, damage) > 0) {
            sync();
        }
        return BodyDamageRules.isLethal(health);
    }

    /**
     * The share of {@code damage} each target that still has health would take right now, before armour
     * ({@link BodyDamageRules#targetShares}); changes nothing.
     * 此刻每个仍有血量的目标部位将分到的 {@code damage} 份额，尚未计护甲（{@link BodyDamageRules#targetShares}）；不做任何修改。
     */
    public int[] targetShares(Set<BodyPart> targets, int damage) {
        return BodyDamageRules.targetShares(health, targets, damage);
    }

    private void sync() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        for (BodyPart part : PARTS) {
            buf.writeVarInt(health[part.ordinal()]);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        for (BodyPart part : PARTS) {
            health[part.ordinal()] = BodyHealthRules.clamp(part, buf.readVarInt());
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        for (BodyPart part : PARTS) {
            String key = nbtKey(part);
            health[part.ordinal()] = tag.contains(key, NbtElement.NUMBER_TYPE)
                    ? BodyHealthRules.clamp(part, tag.getInt(key))
                    : part.maxHealth();
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        for (BodyPart part : PARTS) {
            if (health[part.ordinal()] != part.maxHealth()) {
                tag.putInt(nbtKey(part), health[part.ordinal()]);
            }
        }
    }

    /** The saved key of a part; these are saved data and must not change. / 部位的存档键；属于存档数据，不可更改。 */
    static String nbtKey(BodyPart part) {
        return switch (part) {
            case HEAD -> HEAD_KEY;
            case CHEST -> CHEST_KEY;
            case ABDOMEN -> ABDOMEN_KEY;
            case LEFT_ARM -> LEFT_ARM_KEY;
            case RIGHT_ARM -> RIGHT_ARM_KEY;
            case LEFT_LEG -> LEFT_LEG_KEY;
            case RIGHT_LEG -> RIGHT_LEG_KEY;
        };
    }
}
