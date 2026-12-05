package dev.caecorthus.sparkdlc.role.neutral.koko.live;

import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.PacketByteBuf;

/**
 * Wire snapshot of a minigame, one record per kind, sent every server tick to the streamer and her viewers. Carries
 * everything {@code KokoLiveRenderer} draws, velocities included so moving things can be extrapolated between frames
 * (per sim tick; scale by {@link KokoLiveRules#simTicksPerServerTick}). Layout: kind wire id (byte), hard, progress
 * (byte), goal (byte), then the kind's own fields. {@link #read} rejects an unknown kind or an out-of-range field with
 * a {@link DecoderException}, which makes Minecraft drop the connection.
 * 小游戏的网络快照，每种游戏一个 record，每个服务端刻发给主播及其观众。包含 {@code KokoLiveRenderer} 绘制所需的一切，也包括
 * 速度，以便在两帧之间外推移动物体（单位为每模拟刻；乘以 {@link KokoLiveRules#simTicksPerServerTick}）。布局：种类网络 id
 * （字节）、hard、进度（字节）、目标（字节），然后是该种类自己的字段。{@link #read} 遇到未知种类或越界字段时抛出
 * {@link DecoderException}，Minecraft 会因此断开连接。
 */
public sealed interface KokoLiveFrame permits KokoLiveFrame.Snake, KokoLiveFrame.Pong, KokoLiveFrame.Crossing {
    KokoLiveGameKind kind();

    boolean hard();

    int progress();

    int goal();

    static void write(PacketByteBuf buf, KokoLiveFrame frame) {
        buf.writeByte(frame.kind().wire());
        buf.writeBoolean(frame.hard());
        buf.writeByte(frame.progress());
        buf.writeByte(frame.goal());
        switch (frame) {
            case Snake snake -> snake.writeFields(buf);
            case Pong pong -> pong.writeFields(buf);
            case Crossing crossing -> crossing.writeFields(buf);
        }
    }

    static KokoLiveFrame read(PacketByteBuf buf) {
        int wire = buf.readUnsignedByte();
        KokoLiveGameKind kind;
        try {
            kind = KokoLiveGameKind.fromWire(wire);
        } catch (IllegalArgumentException exception) {
            throw new DecoderException(exception.getMessage(), exception);
        }
        boolean hard = buf.readBoolean();
        int progress = buf.readUnsignedByte();
        int goal = buf.readUnsignedByte();
        return switch (kind) {
            case SNAKE -> Snake.readFields(buf, hard, progress, goal);
            case PONG -> Pong.readFields(buf, hard, progress, goal);
            case CROSSING -> Crossing.readFields(buf, hard, progress, goal);
        };
    }

    /**
     * Snake: {@code cells} head first (cell index, see {@link KokoLiveRules#snakeCell}), {@code bean} = -1 when none,
     * {@code direction} = the {@link KokoLiveInput} bit of the last step, {@code warmup} = sim ticks before it moves.
     * 贪吃蛇：{@code cells} 头在前（格子下标，见 {@link KokoLiveRules#snakeCell}），没有豆子时 {@code bean} = -1，
     * {@code direction} 为上一步的 {@link KokoLiveInput} 位，{@code warmup} 为开始移动前的模拟刻。
     */
    record Snake(boolean hard, int progress, int goal, int warmup, int direction, List<Integer> cells, int bean)
            implements KokoLiveFrame {
        private static final int CELLS = KokoLiveRules.SNAKE_GRID * KokoLiveRules.SNAKE_GRID;

        public Snake {
            cells = List.copyOf(cells);
        }

        @Override
        public KokoLiveGameKind kind() {
            return KokoLiveGameKind.SNAKE;
        }

        private void writeFields(PacketByteBuf buf) {
            buf.writeByte(warmup);
            buf.writeByte(direction);
            buf.writeByte(bean);
            buf.writeByte(cells.size());
            for (int cell : cells) {
                buf.writeByte(cell);
            }
        }

        private static Snake readFields(PacketByteBuf buf, boolean hard, int progress, int goal) {
            int warmup = buf.readUnsignedByte();
            int direction = buf.readUnsignedByte();
            int bean = buf.readByte();
            int count = buf.readUnsignedByte();
            if (Integer.bitCount(direction) != 1 || (direction & ~KokoLiveInput.ALL) != 0 || bean < -1
                    || bean >= CELLS || count == 0 || count > CELLS) {
                throw new DecoderException("Bad Koko snake frame");
            }
            List<Integer> cells = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int cell = buf.readUnsignedByte();
                if (cell >= CELLS) {
                    throw new DecoderException("Bad Koko snake cell " + cell);
                }
                cells.add(cell);
            }
            return new Snake(hard, progress, goal, warmup, direction, cells, bean);
        }
    }

    /**
     * Pong: positions are centres in field units; {@code player*} is her bottom paddle, {@code opponent*} the top one;
     * {@code warmup} / {@code serveDelay} = sim ticks the ball still rests at the centre.
     * 弹球板：位置为中心点的场地坐标；{@code player*} 是她的底部球拍，{@code opponent*} 是顶部球拍；
     * {@code warmup} / {@code serveDelay} 为球还要在中央停留的模拟刻。
     */
    record Pong(boolean hard, int progress, int goal, int warmup, int serveDelay, float ballX, float ballY,
                float ballVx, float ballVy, float playerX, float playerVx, float opponentX, float opponentVx)
            implements KokoLiveFrame {
        @Override
        public KokoLiveGameKind kind() {
            return KokoLiveGameKind.PONG;
        }

        /** Whether the ball is resting (warm-up or serve delay). / 球是否静止（准备时间或发球等待）。 */
        public boolean ballResting() {
            return warmup > 0 || serveDelay > 0;
        }

        private void writeFields(PacketByteBuf buf) {
            buf.writeByte(warmup);
            buf.writeByte(serveDelay);
            buf.writeFloat(ballX);
            buf.writeFloat(ballY);
            buf.writeFloat(ballVx);
            buf.writeFloat(ballVy);
            buf.writeFloat(playerX);
            buf.writeFloat(playerVx);
            buf.writeFloat(opponentX);
            buf.writeFloat(opponentVx);
        }

        private static Pong readFields(PacketByteBuf buf, boolean hard, int progress, int goal) {
            Pong pong = new Pong(hard, progress, goal, buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat());
            if (!finite(pong.ballX, pong.ballY, pong.ballVx, pong.ballVy, pong.playerX, pong.playerVx, pong.opponentX,
                    pong.opponentVx)) {
                throw new DecoderException("Bad Koko pong frame");
            }
            return pong;
        }
    }

    /**
     * Crossing: {@code playerRow} 0 (far sidewalk) .. {@link KokoLiveRules#CROSSING_START_ROW}; {@code moveCooldown}
     * = sim ticks before she may move again; {@code lanes} top (row 1) to bottom.
     * 过马路：{@code playerRow} 从 0（对面人行道）到 {@link KokoLiveRules#CROSSING_START_ROW}；{@code moveCooldown}
     * 为她再次可以移动前的模拟刻；{@code lanes} 从上（第 1 行）到下。
     */
    record Crossing(boolean hard, int progress, int goal, int playerRow, int moveCooldown, List<Lane> lanes)
            implements KokoLiveFrame {
        public Crossing {
            lanes = List.copyOf(lanes);
        }

        @Override
        public KokoLiveGameKind kind() {
            return KokoLiveGameKind.CROSSING;
        }

        /**
         * One lane: signed {@code velocity} (cells per sim tick, positive = rightwards), its cars.
         * 一条车道：带符号的 {@code velocity}（每模拟刻的格数，正值向右）及其车辆。
         */
        public record Lane(float velocity, List<Car> cars) {
            public Lane {
                cars = List.copyOf(cars);
            }
        }

        /**
         * A car covering [start, start + length) on the lane's ring ({@link KokoLiveRules#CROSSING_RING}).
         * 一辆车，覆盖车道环（{@link KokoLiveRules#CROSSING_RING}）上的 [start, start + length)。
         */
        public record Car(float start, float length) {
        }

        private void writeFields(PacketByteBuf buf) {
            buf.writeByte(playerRow);
            buf.writeByte(moveCooldown);
            buf.writeByte(lanes.size());
            for (Lane lane : lanes) {
                buf.writeFloat(lane.velocity());
                buf.writeByte(lane.cars().size());
                for (Car car : lane.cars()) {
                    buf.writeFloat(car.start());
                    buf.writeFloat(car.length());
                }
            }
        }

        private static Crossing readFields(PacketByteBuf buf, boolean hard, int progress, int goal) {
            int playerRow = buf.readUnsignedByte();
            int moveCooldown = buf.readUnsignedByte();
            int laneCount = buf.readUnsignedByte();
            if (playerRow > KokoLiveRules.CROSSING_START_ROW || laneCount != KokoLiveRules.CROSSING_LANES) {
                throw new DecoderException("Bad Koko crossing frame");
            }
            List<Lane> lanes = new ArrayList<>(laneCount);
            for (int i = 0; i < laneCount; i++) {
                float velocity = buf.readFloat();
                int carCount = buf.readUnsignedByte();
                if (!finite(velocity) || carCount > KokoLiveRules.CROSSING_MAX_CARS) {
                    throw new DecoderException("Bad Koko crossing lane");
                }
                List<Car> cars = new ArrayList<>(carCount);
                for (int j = 0; j < carCount; j++) {
                    float start = buf.readFloat();
                    float length = buf.readFloat();
                    if (!finite(start, length) || length <= 0.0F || length > KokoLiveRules.CROSSING_RING) {
                        throw new DecoderException("Bad Koko crossing car");
                    }
                    cars.add(new Car(start, length));
                }
                lanes.add(new Lane(velocity, cars));
            }
            return new Crossing(hard, progress, goal, playerRow, moveCooldown, lanes);
        }
    }

    private static boolean finite(float... values) {
        for (float value : values) {
            if (!Float.isFinite(value)) {
                return false;
            }
        }
        return true;
    }
}
