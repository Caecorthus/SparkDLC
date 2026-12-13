/*
 * A ticket gate pair, re-created on the dark_oak_door that stands where the historical
 * starrailexpress:ticket_gate stood. The gate is a door nobody may swing by hand: every block
 * use against either half is consumed by the device, ticket or none, so the vanilla door logic
 * underneath never fires. Only a matching pass pays an opening — a few seconds of open door,
 * then it closes itself again.
 *
 * 一对票闸，在替代历史 starrailexpress:ticket_gate 的 dark_oak_door 上重建。闸机是任何人都不能
 * 徒手扳动的门：对任意半格的每次方块使用都被设备消耗，有票无票皆然，因此下方的原版门逻辑永不触发。
 * 只有匹配的通行票能支付一次开闸——门开几秒钟，然后自行关闭。
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.compat.mapcontent.OriginalTicketGateBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

/**
 * One ticket gate of one round, keyed by the door's lower half. Opening writes {@code open=true}
 * into both halves of the door block explicitly — the substitute is a plain vanilla door, and
 * writing both halves keeps the pair coherent no matter how the neighbor update of a single
 * write would mirror it. The gate re-opens while open without charging again: it just holds the
 * door open a little longer.
 * <p>
 * 一局中的一台票闸，以门的下半格为键。开闸时向门方块的两个半身显式写入 {@code open=true}——替代
 * 方块是普通原版门，双写保证无论如何镜像，门对都保持一致。门已开时再次用票不重复扣次，只是把开门
 * 时间再延长一点。
 */
final class SceneTicketGate {
    /** How long one paid opening holds the door, in ticks — the original two seconds, also the
     * restored entity's own auto-close. / 一次付费开闸保持门开的时长（tick）——原版两秒，也是还原实体
     * 自身的自动关闭计时。 */
    static final long OPEN_TICKS = OriginalTicketGateBlock.AUTO_CLOSE_TICKS;

    private final ServerWorld world;
    private final BlockPos lower;
    private final String ticketId;
    private long openUntil = Long.MIN_VALUE;

    private SceneTicketGate(ServerWorld world, BlockPos lower, NbtCompound entity) {
        this.world = world;
        this.lower = lower;
        this.ticketId = entity.getString("TicketId");
    }

    /**
     * The archived marker is the canonical configuration. A restored gate whose live block
     * entity already carries a ticket identity is honored too — the world write wins, matching
     * the original where the entity is the configuration.
     * 归档标记是规范配置；已携带票据身份的还原闸机方块实体同样生效——世界写入者优先，与原作
     * 以实体为配置一致。
     */
    static SceneTicketGate parse(ServerWorld world, BlockPos lower, NbtCompound marker) {
        NbtCompound entity = marker.getCompound("originalEntity");
        if (world.getBlockEntity(lower) instanceof OriginalTicketGateBlock.Entity live
                && !live.ticketId().isBlank()) {
            entity = entity.copy();
            entity.putString("TicketId", live.ticketId());
        }
        return new SceneTicketGate(world, lower, entity);
    }

    /**
     * Answers every use of either door half, always consuming it. A matching metered or
     * unmetered pass pays for one opening; bare hands, foreign passes and items that merely look
     * like a ticket are refused, and a gate the export never configured refuses everything.
     * 响应门任意半格的每次使用，且总是消耗该交互。匹配的计量或未计量通行票支付一次开闸；空手、
     * 外来票与只是看着像票的物品一律拒绝；导出中从未配置身份的闸机拒绝一切。
     */
    boolean use(ServerPlayerEntity player) {
        if (!ticketId.isEmpty()) {
            ItemStack ticket = SceneTicket.inHand(player, ticketId);
            if (ticket != null) {
                if (isOpen()) {
                    // A second tap on an open gate extends the same opening instead of charging again.
                    // 门已开时的再次验票只延长同一次开闸，不重复扣次。
                    openUntil = world.getTime() + OPEN_TICKS;
                    if (world.getBlockEntity(lower) instanceof dev.caecorthus.sparkdlc.compat.mapcontent.OriginalTicketGateBlock.Entity gate) {
                        gate.restartAutoClose();
                    }
                    return true;
                }
                if (SceneTicket.consumeUse(ticket)) {
                    open();
                    player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.ticket_gate_passed")
                            .formatted(Formatting.GREEN), true);
                }
                return true;
            }
        }
        player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.ticket_gate_denied")
                .formatted(Formatting.RED), true);
        return true;
    }

    private boolean isOpen() {
        return world.getBlockState(lower).contains(Properties.OPEN) && world.getBlockState(lower).get(Properties.OPEN);
    }

    /** Opens both halves of the door with the wooden-door sound. / 连同木门音效打开门的两个半身。 */
    private void open() {
        setOpen(true);
        world.playSound(null, lower, SoundEvents.BLOCK_WOODEN_DOOR_OPEN, SoundCategory.BLOCKS, 1.0F, 1.0F);
        openUntil = world.getTime() + OPEN_TICKS;
    }

    private void setOpen(boolean open) {
        for (BlockPos half : new BlockPos[]{lower, lower.up()}) {
            BlockState state = world.getBlockState(half);
            if (state.contains(Properties.OPEN) && state.contains(DoorBlock.HALF)) {
                world.setBlockState(half, state.with(Properties.OPEN, open), 10);
            }
        }
    }

    /** Auto-close: the paid opening expires and the door swings shut. / 自动关闭：付费开闸到期，门扇合拢。 */
    void tick(long now) {
        if (openUntil != Long.MIN_VALUE && now >= openUntil) {
            closeNow();
        }
    }

    /** Forces the door shut and forgets the opening, whatever state the timer is in. / 无论计时器状态如何，强制关门并遗忘本次开闸。 */
    void closeNow() {
        if (openUntil != Long.MIN_VALUE && isOpen()) {
            setOpen(false);
            world.playSound(null, lower, SoundEvents.BLOCK_WOODEN_DOOR_CLOSE, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
        openUntil = Long.MIN_VALUE;
    }
}
