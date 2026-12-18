package dev.parkour.client;

import dev.parkour.block.SwingBarBlock;
import net.minecraft.block.BlockState;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Поиск перекладин рядом с руками игрока. */
public final class SwingBars {
    private SwingBars() {
    }

    /** Расстояние от оси перекладины до ног при вертикальном висе: руки на высоте головы + 0.2. */
    public static final double R = 2.0;

    public record Bar(BlockPos pos, Direction.Axis axis) {
        public double y() {
            return pos.getY() + SwingBarBlock.BAR_Y;
        }

        /** Единичный вектор поперёк перекладины (в сторону +). */
        public Vec3d perp() {
            return axis == Direction.Axis.X ? new Vec3d(0, 0, 1) : new Vec3d(1, 0, 0);
        }

        /** Горизонтальная координата оси поперёк перекладины. */
        public double perpCenter() {
            return axis == Direction.Axis.X ? pos.getZ() + 0.5 : pos.getX() + 0.5;
        }
    }

    /** Перекладина, до которой игрок достаёт руками прямо сейчас, иначе null. */
    public static Bar find(ClientPlayerEntity p, BlockPos exclude) {
        double hands = p.getY() + R;
        Bar best = null;
        double bestScore = 1e9;
        int bx = MathHelper.floor(p.getX()), bz = MathHelper.floor(p.getZ());
        int by0 = MathHelper.floor(p.getY() + 1.0), by1 = MathHelper.floor(p.getY() + 3.2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int y = by0; y <= by1; y++) {
                    BlockPos pos = new BlockPos(bx + dx, y, bz + dz);
                    if (pos.equals(exclude)) continue;
                    BlockState st = p.getWorld().getBlockState(pos);
                    if (!(st.getBlock() instanceof SwingBarBlock)) continue;
                    Bar bar = new Bar(pos, st.get(SwingBarBlock.AXIS));
                    double dy = hands - bar.y();
                    if (dy < -0.75 || dy > 0.35) continue;
                    boolean x = bar.axis() == Direction.Axis.X;
                    double along = (x ? p.getX() : p.getZ()) - (x ? pos.getX() : pos.getZ()) - 0.5;
                    double perp = Math.abs((x ? p.getZ() : p.getX()) - bar.perpCenter());
                    if (Math.abs(along) > 0.85 || perp > 0.8) continue;
                    double score = perp + Math.abs(dy) * 0.5;
                    if (score < bestScore) {
                        bestScore = score;
                        best = bar;
                    }
                }
            }
        }
        return best;
    }
}
