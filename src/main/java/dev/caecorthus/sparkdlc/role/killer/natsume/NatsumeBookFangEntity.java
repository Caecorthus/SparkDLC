package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Ownable;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * One "book fang" of Natsume's Book Fangs skill: the vanilla evoker fang retold as an enchanting-table book. Visual
 * only: it deals no damage and has no collision; the skill service decides who is hit and when, and spawns the books
 * with a warmup that lines their bite up with its own hit tick.
 * <p>
 * Timeline, in ticks relative to the bite B (= the tick the server sends status {@link #BITE_STATUS}):
 * <ul>
 *   <li>before {@code B - RISE_TICKS}: nothing is drawn;</li>
 *   <li>{@code B - RISE_TICKS .. B}: the book rises out of the floor and opens wide ({@link #getRiseProgress});
 *       the client times this from the synced warmup and its own age, so a warmup shorter than {@link #RISE_TICKS}
 *       starts the rise part-way;</li>
 *   <li>B: the server sends {@link #BITE_STATUS}; the client plays the evoker fang sound (only on a book spawned with it on) and the book snaps shut,
 *       then lingers and sinks back into the floor over the vanilla fang's 20 ticks ({@link #getAnimationProgress});</li>
 *   <li>{@code B + 22}: the server discards it (vanilla {@code EvokerFangsEntity} lifetime).</li>
 * </ul>
 * Never saved (the entity type disables saving) and never summonable, so it keeps no NBT and its owner is a plain
 * field.
 * 夏目安安「书页尖牙」技能的一颗尖牙：把原版唤魔者尖牙换成附魔台上的书。仅用于表现：不造成伤害、没有碰撞；谁被咬中、何时
 * 咬中由技能服务决定，它生成书时给出的预热时长让书的咬合与它自己的命中刻对齐。
 * 时间轴（以咬合刻 B 为基准，B 为服务端发送状态 {@link #BITE_STATUS} 的那一刻）：B - RISE_TICKS 之前什么都不画；
 * B - RISE_TICKS 到 B，书从地面升起并张大（{@link #getRiseProgress}），客户端按同步的预热时长和自身年龄计时，预热短于
 * {@link #RISE_TICKS} 时从中途开始升起；B 时服务端发送 {@link #BITE_STATUS}，客户端播放唤魔者尖牙音效（仅限生成时开启了音效的书），书猛然合上，随后在
 * 原版尖牙的 20 刻内停留并沉回地面（{@link #getAnimationProgress}）；B + 22 时服务端移除它（原版 EvokerFangsEntity 的寿命）。
 * 从不存盘（实体类型禁用了保存）且不可召唤，因此不带 NBT，主人只是普通字段。
 */
public class NatsumeBookFangEntity extends Entity implements Ownable {

    /** Entity status that starts the bite on the client, the same byte vanilla fangs use. / 在客户端触发咬合的实体状态，与原版尖牙相同。 */
    public static final byte BITE_STATUS = 4;
    /**
     * Ticks the book spends rising and opening before it bites. A warmup of at least this many ticks shows the whole
     * rise. / 咬合前书升起并张开所用的刻数。预热不少于这么多刻时可以看到完整的升起过程。
     */
    public static final int RISE_TICKS = 8;
    /** Vanilla fang: ticks from the bite to the discard. / 原版尖牙：从咬合到移除的刻数。 */
    private static final int BITE_LIFETIME_TICKS = 22;

    /**
     * Ticks from spawn to the bite, synced so the client can start the rise before the bite status arrives.
     * 从生成到咬合的刻数；同步给客户端，使它能在咬合状态到达之前开始升起。
     */
    private static final TrackedData<Integer> WARMUP =
            DataTracker.registerData(NatsumeBookFangEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /**
     * Whether this book plays the bite sound, synced like the warmup. The skill turns it on for one book per row so a
     * 45-book cast does not stack 45 fang sounds; the glyph particles stay on every book.
     * 这本书咬合时是否播放音效，与预热时长一样同步。技能每排只为一本书开启，避免一次 45 本书叠加 45 个尖牙音效；附魔符文粒子
     * 仍在每本书上出现。
     */
    private static final TrackedData<Boolean> PLAYS_BITE_SOUND =
            DataTracker.registerData(NatsumeBookFangEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    // Server side / 服务端
    private int warmup;
    private boolean startedAttack;
    @Nullable
    private LivingEntity owner;
    // Shared: counts down after the bite (server: discard; client: animation). / 共用：咬合后倒数（服务端用于移除，客户端用于动画）。
    private int ticksLeft = BITE_LIFETIME_TICKS;
    // Client side / 客户端
    private boolean playingAnimation;

    public NatsumeBookFangEntity(EntityType<? extends NatsumeBookFangEntity> type, World world) {
        super(type, world);
    }

    /**
     * Spawns one book fang standing on the given position (the caller picks the floor y, like vanilla
     * {@code conjureFangs}), facing {@code yawDegrees}, biting {@code warmupTicks} ticks after its first tick.
     * 在给定位置（地面高度由调用方决定，同原版 conjureFangs）生成一颗书页尖牙，朝向 yawDegrees，在首次 tick 之后
     * warmupTicks 刻咬合。
     */
    public static void spawn(ServerWorld world, double x, double y, double z, float yawDegrees, int warmupTicks,
                             @Nullable LivingEntity owner) {
        spawn(world, x, y, z, yawDegrees, warmupTicks, owner, true);
    }

    /**
     * As {@link #spawn(ServerWorld, double, double, double, float, int, LivingEntity)}, choosing whether this book plays
     * the bite sound. / 同上，并指定这本书咬合时是否播放音效。
     */
    public static void spawn(ServerWorld world, double x, double y, double z, float yawDegrees, int warmupTicks,
                             @Nullable LivingEntity owner, boolean playsBiteSound) {
        NatsumeBookFangEntity fang = SparkDlcEntities.natsumeBookFang().create(world);
        if (fang == null) {
            return;
        }
        fang.refreshPositionAndAngles(x, y, z, yawDegrees, 0.0F);
        fang.warmup = Math.max(0, warmupTicks);
        // Set before the spawn so the value goes out with the spawn packet (non-default tracked values are sent then).
        // 在生成前设置，使该值随生成数据包一起发出（非默认的追踪数据会在那时发送）。
        fang.dataTracker.set(WARMUP, fang.warmup);
        fang.dataTracker.set(PLAYS_BITE_SOUND, playsBiteSound);
        fang.owner = owner;
        world.spawnEntity(fang);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(WARMUP, 0);
        builder.add(PLAYS_BITE_SOUND, true);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient()) {
            if (this.playingAnimation) {
                --this.ticksLeft;
            }
            return;
        }
        // Vanilla counting: the bite goes out on the tick the counter drops below zero.
        // 原版计数方式：计数降到零以下的那一刻发出咬合。
        if (--this.warmup < 0) {
            if (!this.startedAttack) {
                this.getWorld().sendEntityStatus(this, BITE_STATUS);
                this.startedAttack = true;
            }
            if (--this.ticksLeft < 0) {
                this.discard();
            }
        }
    }

    @Override
    public void handleStatus(byte status) {
        super.handleStatus(status);
        if (status != BITE_STATUS) {
            return;
        }
        this.playingAnimation = true;
        if (this.dataTracker.get(PLAYS_BITE_SOUND) && !this.isSilent()) {
            this.getWorld().playSound(this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_EVOKER_FANGS_ATTACK,
                    this.getSoundCategory(), 1.0F, this.random.nextFloat() * 0.2F + 0.85F, false);
        }
        // A few enchanting glyphs fly into the closing book. / 几枚附魔符文飞入合上的书中。
        for (int i = 0; i < 4; i++) {
            this.getWorld().addParticle(ParticleTypes.ENCHANT,
                    this.getX(), this.getY() + 0.4D, this.getZ(),
                    (this.random.nextDouble() - 0.5D) * 1.2D,
                    this.random.nextDouble() * 0.6D,
                    (this.random.nextDouble() - 0.5D) * 1.2D);
        }
    }

    /**
     * Client: 0 to 1 over the {@link #RISE_TICKS} before the bite, 0 while the book is still hidden; 1 once the bite
     * has started. / 客户端：咬合前 {@link #RISE_TICKS} 刻内从 0 到 1，书仍隐藏时为 0；咬合开始后为 1。
     */
    public float getRiseProgress(float tickDelta) {
        if (this.playingAnimation) {
            return 1.0F;
        }
        int warmupTicks = this.dataTracker.get(WARMUP);
        float riseStart = warmupTicks - RISE_TICKS;
        float progress = (this.age + tickDelta - riseStart) / RISE_TICKS;
        return Math.max(0.0F, Math.min(1.0F, progress));
    }

    /**
     * Client, vanilla {@code EvokerFangsEntity#getAnimationProgress}: 0 before the bite, then 0 to 1 over the 20 ticks
     * after it. / 客户端，同原版 EvokerFangsEntity#getAnimationProgress：咬合前为 0，之后 20 刻内从 0 到 1。
     */
    public float getAnimationProgress(float tickDelta) {
        if (!this.playingAnimation) {
            return 0.0F;
        }
        int i = this.ticksLeft - 2;
        return i <= 0 ? 1.0F : 1.0F - ((float) i - tickDelta) / 20.0F;
    }

    /** Client: whether the bite has started. / 客户端：咬合是否已开始。 */
    public boolean isBiting() {
        return this.playingAnimation;
    }

    @Override
    @Nullable
    public LivingEntity getOwner() {
        return this.owner != null && !this.owner.isRemoved() ? this.owner : null;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    /** Nothing to collide with: the hits are decided by the skill service. / 没有碰撞：命中由技能服务判定。 */
    @Override
    public boolean isCollidable() {
        return false;
    }
}
