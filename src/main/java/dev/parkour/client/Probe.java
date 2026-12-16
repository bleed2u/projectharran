package dev.parkour.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

/** Поиск стен и краёв блоков по реальным коллизиям (работает со ступенями, плитами, заборами). */
public final class Probe {
    /** face: координата грани стены по оси dir, top: высота верхней кромки. */
    public record Ledge(Direction dir, double face, double top) {
        /** Точка относительно грани: depth > 0 внутрь блока, side > 0 влево. */
        public Vec3d at(Vec3d from, double depth, double side, double y) {
            Direction left = dir.rotateYCounterclockwise();
            double along = face + depth * (dir.getOffsetX() + dir.getOffsetZ());
            double x = dir.getAxis() == Direction.Axis.X ? along : from.x + left.getOffsetX() * side;
            double z = dir.getAxis() == Direction.Axis.Z ? along : from.z + left.getOffsetZ() * side;
            return new Vec3d(x, y, z);
        }
    }

    public static boolean fits(ClientPlayerEntity p, Vec3d feet, double height) {
        Box box = new Box(feet.x - 0.29, feet.y + 0.01, feet.z - 0.29, feet.x + 0.29, feet.y + height, feet.z + 0.29);
        return p.getWorld().isSpaceEmpty(p, box);
    }

    public static boolean wall(ClientPlayerEntity p, Direction d, double dist) {
        Box box = p.getBoundingBox().contract(0.05, 0.2, 0.05).offset(d.getOffsetX() * dist, 0, d.getOffsetZ() * dist);
        return !p.getWorld().isSpaceEmpty(p, box);
    }

    /** Есть ли впереди стена выше пояса на расстоянии до maxDist. */
    public static boolean tallWall(ClientPlayerEntity p, Direction d, double maxDist) {
        for (double dist = 0.15; dist <= maxDist; dist += 0.15) {
            Vec3d at = p.getPos().add(d.getOffsetX() * dist, 0, d.getOffsetZ() * dist);
            Box box = new Box(at.x - 0.25, at.y + 1.35, at.z - 0.25, at.x + 0.25, at.y + 1.75, at.z + 0.25);
            if (!p.getWorld().isSpaceEmpty(p, box)) return true;
        }
        return false;
    }

    /** Самый низкий край перед игроком с высотой от minH до maxH над ногами. */
    public static Ledge find(ClientPlayerEntity p, Direction d, double reach, double minH, double maxH) {
        Vec3d pos = p.getPos();
        int sx = d.getOffsetX(), sz = d.getOffsetZ();
        Box strip = new Box(pos.x - 0.1, pos.y + 0.1, pos.z - 0.1, pos.x + 0.1, pos.y + maxH, pos.z + 0.1)
                .stretch(sx * (0.3 + reach), 0, sz * (0.3 + reach));
        Ledge best = null;
        for (VoxelShape shape : p.getWorld().getBlockCollisions(p, strip)) {
            for (Box b : shape.getBoundingBoxes()) {
                if (!b.intersects(strip)) continue;
                double h = b.maxY - pos.y;
                if (h < minH || h > maxH) continue;
                double face = sx > 0 ? b.minX : sx < 0 ? b.maxX : sz > 0 ? b.minZ : b.maxZ;
                Ledge ledge = new Ledge(d, face, b.maxY);
                if (!fits(p, ledge.at(pos, 0.35, 0, b.maxY), 1.5)) continue;
                if (best == null || ledge.top() < best.top()) best = ledge;
            }
        }
        return best;
    }
}
