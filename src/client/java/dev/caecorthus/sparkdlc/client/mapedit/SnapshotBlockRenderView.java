package dev.caecorthus.sparkdlc.client.mapedit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.ColorResolver;
import net.minecraft.world.chunk.light.LightingProvider;
import org.jetbrains.annotations.Nullable;

/**
 * The read-only block view of one extracted scenery clip: the whole transmission of every section at
 * once, so a block face against a neighbouring section sees the real neighbour instead of a cut edge.
 * Positions inside the clip box read the frozen snapshot — states, block light and sky light exactly as
 * the extraction transmitted them — while positions outside the box are always air (the extraction
 * transmits air there, so the cut edge stays visible) whose light and biome colors come from the
 * {@code fallback} world when one exists: the source region still physically stands in the same map the
 * belt plays in, and the cut faces should light like the real neighbours rather than pitch-black walls.
 * 一个已提取外景片段的只读方块视图：一次性共享全部 section 的传输内容，因此贴着相邻 section 的方块面
 * 看到的是真实邻居而非切面。片段盒内的位置读取冻结快照——状态、方块光与天空光与提取传输逐字一致——
 * 而盒外位置一律为空气（提取向那里传输空气，切口保持可见），其光照与群系颜色在存在 {@code fallback}
 * 世界时取自该世界：源区域物理上仍立在传送带播放的同一张地图里，切面应当像真实邻居一样受光，而非
 * 漆黑的墙。
 * <p>
 * Layout contract of one frame, fixed by {@code MapScenerySectionS2CPacket}: {@code states} is the raw
 * block-state registry ids in {@code (y << 8) | (z << 4) | x} order, {@code block_light}/{@code sky_light}
 * the 2048-byte nibble arrays with the even index in the low nibble and the odd index in the high one.
 * Nothing here decodes block states at construction: the raw accessors stay usable in plain unit tests
 * without a bootstrapped registry. / 单帧布局契约由 {@code MapScenerySectionS2CPacket} 固定：
 * {@code states} 为 {@code (y << 8) | (z << 4) | x} 顺序的原始方块状态注册 id，
 * {@code block_light}/{@code sky_light} 为 2048 字节 nibble 数组、偶数索引占低 nibble、奇数索引占高
 * nibble。构造时绝不解码方块状态：原始访问器无需引导注册表的纯单元测试即可使用。
 */
public final class SnapshotBlockRenderView implements BlockRenderView {
    /** Open-air fallback when no world backs the view: full sky light, no block light. / 无世界支撑视图时的露天兜底：满天空光、无方块光。 */
    public static final int OPEN_SKY_LIGHT = 15;

    /** The fixed plains grass green of the no-fallback tint, keeping foliage and water coloured rather than black. / 无 fallback 染色时的固定平原草绿，让树叶与水保持染色而非发黑。 */
    private static final int PLAINS_GRASS = 0x91BD59;

    /** One decoded section frame; arrays are copied out of the network NBT once. / 一个已解码的 section 帧；数组一次性从网络 NBT 拷出。 */
    private static final class Frame {
        final int baseX;
        final int baseY;
        final int baseZ;
        final int[] states;
        final byte[] blockLight;
        final byte[] skyLight;

        Frame(int baseX, int baseY, int baseZ, int[] states, byte[] blockLight, byte[] skyLight) {
            this.baseX = baseX;
            this.baseY = baseY;
            this.baseZ = baseZ;
            this.states = states;
            this.blockLight = blockLight;
            this.skyLight = skyLight;
        }
    }

    private final Map<Long, Frame> frames = new HashMap<>();
    private final Box box;
    private final @Nullable BlockRenderView fallback;
    private final int bottomY;
    private final int height;

    /**
     * Shares every frame of the clip over the {@code fallback} world (usually the client world the
     * source was cut from; may be null in tests). Malformed or incomplete frames are skipped rather
     * than guessed at — the controller validates lengths before storing, so this only defends the
     * boundary. / 在 {@code fallback} 世界（通常是切出源区域的客户端世界；测试中可为 null）之上共享
     * 片段的全部帧。畸形或不完整的帧跳过而非猜测——控制器在存储前已校验长度，此处仅防御边界。
     */
    public SnapshotBlockRenderView(Box source, List<NbtCompound> sections, @Nullable BlockRenderView fallback) {
        this.box = source;
        this.fallback = fallback;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (NbtCompound frame : sections) {
            if (!frame.contains("states", NbtElement.INT_ARRAY_TYPE)) {
                continue;
            }
            int[] states = frame.getIntArray("states");
            byte[] blockLight = frame.getByteArray("block_light");
            byte[] skyLight = frame.getByteArray("sky_light");
            if (states.length != 4096 || blockLight.length != 2048 || skyLight.length != 2048) {
                continue;
            }
            int sx = frame.getInt("sx");
            int sy = frame.getInt("sy");
            int sz = frame.getInt("sz");
            frames.put(key(sx, sy, sz), new Frame(sx << 4, sy << 4, sz << 4, states, blockLight, skyLight));
            minY = Math.min(minY, sy << 4);
            maxY = Math.max(maxY, (sy << 4) + 16);
        }
        if (fallback != null) {
            bottomY = fallback.getBottomY();
            height = fallback.getHeight();
        } else if (!frames.isEmpty()) {
            bottomY = minY;
            height = Math.max(1, maxY - minY);
        } else {
            bottomY = (int) Math.floor(source.minY);
            height = Math.max(1, (int) Math.ceil(source.maxY) - bottomY);
        }
    }

    /** The vanilla section-key packing, sign-extended; consistent hashing is all this map needs. / 原版 section 键打包，符号扩展；该映射只需要一致的散列。 */
    public static long key(int sx, int sy, int sz) {
        return ((long) sx & 0x3FFFFFL) << 42 | ((long) sy & 0xFFFFFL) << 22 | ((long) sz & 0x3FFFFFL);
    }

    /** The source box this view was cut from. / 本视图切出的源盒。 */
    public Box box() {
        return box;
    }

    /** The number of well-formed frames backing the view. / 支撑视图的良好帧数。 */
    public int frameCount() {
        return frames.size();
    }

    /**
     * The raw registry id at one absolute position, or {@code -1} when the position sits outside the
     * clip box or inside a section the transmission never delivered. Pure integer arithmetic — the
     * tests exercise this without a block registry. / 某绝对位置上的原始注册 id；位置在片段盒外或落在
     * 传输从未交付的 section 内时为 {@code -1}。纯整数运算——测试无需方块注册表即可演练。
     */
    public int rawStateAt(int x, int y, int z) {
        Frame frame = frameAt(x, y, z);
        if (frame == null) {
            return -1;
        }
        return frame.states[index(x, y, z)];
    }

    /**
     * The transmitted light level of one type at one absolute position inside the clip, or {@code -1}
     * when no snapshot data covers the position. The nibble layout is the corrected protocol: even
     * index low, odd index high. / 片段内某绝对位置一种光照的传输等级；无快照数据覆盖该位置时为
     * {@code -1}。nibble 布局为修正后的协议：偶数索引低、奇数索引高。
     */
    public int rawLightAt(LightType type, int x, int y, int z) {
        if (type != LightType.BLOCK && type != LightType.SKY) {
            return -1;
        }
        Frame frame = frameAt(x, y, z);
        if (frame == null) {
            return -1;
        }
        int index = index(x, y, z);
        byte[] array = type == LightType.BLOCK ? frame.blockLight : frame.skyLight;
        int packed = array[index >> 1] & 0xFF;
        return (index & 1) == 0 ? packed & 0xF : (packed >> 4) & 0xF;
    }

    private @Nullable Frame frameAt(int x, int y, int z) {
        if (!contains(x, y, z)) {
            return null;
        }
        return frames.get(key(x >> 4, y >> 4, z >> 4));
    }

    /** Membership in the transmitted clip box; the frames outside it carry air and no light anyway. / 传输片段盒的成员判定；盒外的帧反正只带空气与零光照。 */
    public boolean contains(int x, int y, int z) {
        return x >= box.minX && x < box.maxX && y >= box.minY && y < box.maxY && z >= box.minZ && z < box.maxZ;
    }

    /** The in-section index of one absolute position, valid only for positions inside a frame. / 某绝对位置的 section 内索引，仅对帧内位置有效。 */
    private static int index(int x, int y, int z) {
        return ((y & 15) << 8) | ((z & 15) << 4) | (x & 15);
    }

    /** The light the mesh should bake at one position: the frozen snapshot inside the clip, the live
     * world outside it when a fallback exists, open air as the last resort. / 网格应在某位置烘焙的光照：
     * 片段内取冻结快照，存在 fallback 时盒外取实时世界，最后兜底为露天。 */
    private int effectiveLight(LightType type, int x, int y, int z) {
        int transmitted = rawLightAt(type, x, y, z);
        if (transmitted >= 0) {
            return transmitted;
        }
        if (fallback != null) {
            return fallback.getLightLevel(type, new BlockPos(x, y, z));
        }
        return type == LightType.SKY ? OPEN_SKY_LIGHT : 0;
    }

    // ---------------------------------------------------------------------------------------------
    // BlockRenderView / 方块渲染视图
    // ---------------------------------------------------------------------------------------------

    @Override
    public BlockState getBlockState(BlockPos pos) {
        int raw = rawStateAt(pos.getX(), pos.getY(), pos.getZ());
        if (raw < 0) {
            return Blocks.AIR.getDefaultState();
        }
        BlockState state = Block.getStateFromRawId(raw);
        return state == null ? Blocks.AIR.getDefaultState() : state;
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    /** Snapshot sections carry no block entities; models render their static parts only. / 快照 section 不携带方块实体；模型仅渲染静态部分。 */
    @Override
    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public int getLightLevel(LightType type, BlockPos pos) {
        return effectiveLight(type, pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public int getBaseLightLevel(BlockPos pos, int ambientDarkness) {
        int sky = Math.max(0, effectiveLight(LightType.SKY, pos.getX(), pos.getY(), pos.getZ()) - ambientDarkness);
        int block = effectiveLight(LightType.BLOCK, pos.getX(), pos.getY(), pos.getZ());
        return Math.max(sky, block);
    }

    @Override
    public boolean isSkyVisible(BlockPos pos) {
        return effectiveLight(LightType.SKY, pos.getX(), pos.getY(), pos.getZ()) >= OPEN_SKY_LIGHT;
    }

    /** The classic diffuse shading of vanilla terrain: full light from above, dimmed on the sides. / 原版地形的经典漫射明暗：顶面全亮，侧面压暗。 */
    @Override
    public float getBrightness(Direction direction, boolean shaded) {
        if (!shaded) {
            return 1.0F;
        }
        return switch (direction) {
            case DOWN -> 0.5F;
            case UP -> 1.0F;
            case NORTH, SOUTH -> 0.8F;
            default -> 0.6F;
        };
    }

    /** The fallback world's lighting provider when one exists, so lightmap-aware consumers behave
     * exactly as they do over the real terrain. / 存在 fallback 世界时返回其光照提供器，使感知光照图的
     * 消费者行为与真实地形上完全一致。 */
    @Override
    public @Nullable LightingProvider getLightingProvider() {
        return fallback == null ? null : fallback.getLightingProvider();
    }

    /** Biome colors follow the real world at the source position when a fallback exists — the region
     * still stands there — and fall back to a fixed plains green otherwise. / 存在 fallback 时群系颜色
     * 跟随源位置的真实世界——该区域仍立在那里——否则退回固定的平原绿。 */
    @Override
    public int getColor(BlockPos pos, ColorResolver colorResolver) {
        if (fallback != null) {
            return fallback.getColor(pos, colorResolver);
        }
        return PLAINS_GRASS;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public int getBottomY() {
        return bottomY;
    }
}
