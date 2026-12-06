package dev.caecorthus.sparkdlc.entity;

import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionService;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;

/**
 * The planted bomb of the demolition mode ({@code sparkdlc:planted_bomb}, owner 2026-12-06): what stands on a bomb
 * site and is drawn as a small block of TNT. It holds no state: the round's {@code DemolitionRoundComponent} says
 * whether and where a bomb is planted, and the fuse is Wathe's round clock. A right click on it, repeated by the
 * client while the use button is held, is a defender's defusal ({@link DemolitionService#defuseClick}). Crosshair
 * targetable, never an obstacle, and nothing but its round removes it. It is never saved: the round puts it back
 * where its component says the bomb stands (after a restart, or when its chunk is loaded again), and one that
 * belongs to no round removes itself.
 * 爆破模式中已安放的炸弹（{@code sparkdlc:planted_bomb}，所有者 2026-12-06）：立在安放点上，画成一小块 TNT。它不保存任何状态：
 * 是否安放、安放在哪里由对局的 {@code DemolitionRoundComponent} 说了算，引信就是 Wathe 的对局时钟。对它右键（按住使用键时由客户端
 * 重复发送）即防守方的拆除（{@link DemolitionService#defuseClick}）。可被准星选中，从不阻挡，除所属对局外没有任何东西能移除它。它从不
 * 存盘：对局会按其组件记录的位置把它放回去（重启之后，或其区块重新加载时）；不属于任何对局的炸弹会自行消失。
 */
public class PlantedBombEntity extends Entity {
    private static final int ORPHAN_CHECK_INTERVAL = 20;

    public PlantedBombEntity(EntityType<? extends PlantedBombEntity> type, World world) {
        super(type, world);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient && age % ORPHAN_CHECK_INTERVAL == 0 && !DemolitionService.isPlantedBomb(this)) {
            discard();
        }
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            DemolitionService.defuseClick(serverPlayer, this);
        }
        // CONSUME on both sides: the click is taken, and the arm does not swing five times a second while held.
        // 两端都返回 CONSUME：点击已被接受，按住时手臂也不会每秒挥动五次。
        return ActionResult.CONSUME;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    // ---- Hit geometry: crosshair-targetable, never an obstacle / 可被准星选中，从不阻挡 ----

    @Override
    public boolean canHit() {
        return !isRemoved();
    }

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    public PistonBehavior getPistonBehavior() {
        return PistonBehavior.IGNORE;
    }

    @Override
    public boolean isImmuneToExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }
}
