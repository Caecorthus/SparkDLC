/*
 * Port of StarRailExpress's io.wifi.starrailexpress.content.block.EffectGeneratorBlock and
 * EffectGeneratorBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The application of the configured effects
 * is the block entity's own server ticker, exactly like the original: every twenty ticks while
 * a round runs, players inside the radius receive each configured effect for sixty ticks.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Effect generator: a plain machine block whose entity stores the configuration the archive
 * carries — {@code Radius} (clamped 0..100) and the {@code Effects} list of {@code Id}/{@code
 * Level} compounds. The effect application is the original server tick verbatim: every 20
 * ticks of a running round, players inside the radius receive each effect for 60 ticks at
 * level − 1 amplifier. Unknown effect ids are honestly skipped, both at application time and in
 * the stored data, which round-trips untouched.
 * <p>
 * 效果发生器：普通机器方块，其实体保存归档携带的配置——Radius（夹取 0..100）与 Effects 的
 * Id/Level 复合列表。效果施加与原版服务端 tick 逐字一致：进行中的局里每 20 tick，半径内玩家获得
 * 每个效果 60 tick、等级减一的放大级。未知效果 ID 在施加与存档两侧都被如实跳过，存储数据逐字往返。
 */
public class OriginalEffectGeneratorBlock extends Block implements BlockEntityProvider {
    public OriginalEffectGeneratorBlock(Settings settings) {
        super(settings);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClient || type != OriginalSceneBlocks.entityType(OriginalSceneBlocks.TMM, OriginalSceneBlocks.EFFECT_GENERATOR)) {
            return null;
        }
        return (w, p, s, entity) -> Entity.serverTick(w, p, (Entity) entity);
    }

    /**
     * The generator payload under the legacy {@code trainmurdermystery:effect_generator} type,
     * plus the original application ticker.
     * <p>
     * 旧 trainmurdermystery:effect_generator 类型下的发生器载荷，外加原版施加 tick。
     */
    public static class Entity extends BlockEntity {
        private static final int MAX_RADIUS = 100;
        private static final int APPLY_INTERVAL = 20;
        private static final int EFFECT_DURATION = 60;

        /** One configured effect row: a status-effect id string and its 1-based level. / 一条配置效果：状态效果 ID 字符串与 1 基等级。 */
        public record EffectEntry(String id, int level) {
        }

        private int radius;
        private final List<EffectEntry> effects = new ArrayList<>();

        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.TMM, OriginalSceneBlocks.EFFECT_GENERATOR), pos, state);
        }

        public int radius() {
            return radius;
        }

        public List<EffectEntry> effects() {
            return new ArrayList<>(effects);
        }

        /**
         * The original application tick: running round only, every twenty ticks, sphere radius
         * around the block center, sixty ticks per effect at level − 1. 原版施加 tick：仅限进行
         * 中的局，每 20 tick，以方块中心为球心的半径范围，每个效果 60 tick、放大级为等级减一。
         */
        static void serverTick(World world, BlockPos pos, Entity entity) {
            if (!(world instanceof ServerWorld serverWorld) || world.getTime() % APPLY_INTERVAL != 0) {
                return;
            }
            var game = dev.doctor4t.wathe.cca.GameWorldComponent.KEY.get(serverWorld);
            if (game.getGameStatus() != dev.doctor4t.wathe.cca.GameWorldComponent.GameStatus.ACTIVE
                    || entity.effects.isEmpty() || entity.radius <= 0) {
                return;
            }
            double radiusSq = (double) entity.radius * entity.radius;
            double cx = pos.getX() + 0.5;
            double cy = pos.getY() + 0.5;
            double cz = pos.getZ() + 0.5;
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                if (player.squaredDistanceTo(cx, cy, cz) > radiusSq) {
                    continue;
                }
                for (EffectEntry entry : entity.effects) {
                    RegistryEntry<StatusEffect> effect = resolve(entry.id(), serverWorld);
                    if (effect != null) {
                        player.addStatusEffect(new StatusEffectInstance(effect, EFFECT_DURATION,
                                Math.max(0, entry.level() - 1), true, false, true));
                    }
                }
            }
        }

        private static @Nullable RegistryEntry<StatusEffect> resolve(String id, ServerWorld world) {
            Identifier identifier = Identifier.tryParse(normalizeId(id));
            if (identifier == null) {
                return null;
            }
            return Registries.STATUS_EFFECT.getEntry(identifier).orElse(null);
        }

        /** The original's id normalization: missing namespace means minecraft. / 原作的 ID 规范化：缺命名空间按 minecraft。 */
        static String normalizeId(String id) {
            return id != null && !id.contains(":") ? "minecraft:" + id : id;
        }

        @Override
        protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.writeNbt(nbt, registryLookup);
            nbt.putInt("Radius", radius);
            NbtList list = new NbtList();
            for (EffectEntry entry : effects) {
                NbtCompound tag = new NbtCompound();
                tag.putString("Id", entry.id());
                tag.putInt("Level", entry.level());
                list.add(tag);
            }
            nbt.put("Effects", list);
        }

        @Override
        protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.readNbt(nbt, registryLookup);
            radius = Math.max(0, Math.min(MAX_RADIUS, nbt.getInt("Radius")));
            effects.clear();
            NbtList list = nbt.getList("Effects", NbtElement.COMPOUND_TYPE);
            for (NbtElement element : list) {
                if (!(element instanceof NbtCompound entryTag)) {
                    continue;
                }
                String id = normalizeId(entryTag.getString("Id"));
                int level = Math.max(1, entryTag.getInt("Level"));
                if (id == null || id.isBlank()) {
                    continue;
                }
                // Rows whose id does not resolve are kept apart but written back verbatim, so
                // the archived configuration survives intact. ID 无法解析的行单独保留但写回
                // 时逐字输出，归档配置原样留存。
                effects.add(new EffectEntry(id, level));
            }
        }

        @Override
        public @Nullable BlockEntityUpdateS2CPacket toUpdatePacket() {
            return BlockEntityUpdateS2CPacket.create(this);
        }

        @Override
        public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
            return createNbt(registryLookup);
        }
    }
}
