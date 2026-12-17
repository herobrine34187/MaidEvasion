package herobrine34187.maidevasion.logic;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import herobrine34187.maidevasion.state.MaidRuntimeState;
import herobrine34187.maidevasion.state.MaidRuntimeState.ThreatSlot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Roll direction policy: with two slot enemies use the perpendicular to their connecting line on the side
 * away from that line; with one enemy roll away from it. (Legacy helper {@code awayFrom} also exists.)
 * 翻滚方向策略：两名槽位敌人时沿两人连线垂线并取远离连线的一侧；单个敌人时远离该敌人。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class DirectionPolicy {
    private DirectionPolicy() {
    }

    public static Vec3 rollDirection(ServerLevel level, EntityMaid maid, MaidRuntimeState rt) {
        Mob first = null;
        Mob second = null;
        for (ThreatSlot slot : rt.slots) {
            if (!slot.present()) {
                continue;
            }
            if (level.getEntity(slot.uuid) instanceof Mob mob && mob.isAlive()) {
                if (first == null) {
                    first = mob;
                } else {
                    second = mob;
                    break;
                }
            }
        }
        if (first != null && second != null) {
            return perpendicularAway(maid, first.position(), second.position());
        }
        if (first != null) {
            return awayFrom(maid, first.position());
        }
        // No live slot enemy: roll along the current backward direction? Wait instead. / 没有可用槽位敌人时不翻滚。
        return null;
    }

    public static Vec3 perpendicularAway(EntityMaid maid, Vec3 a, Vec3 b) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        double len = Math.hypot(dx, dz);
        if (!Double.isFinite(len) || len < 1.0E-4D) {
            return awayFrom(maid, new Vec3((a.x + b.x) * 0.5D, a.y, (a.z + b.z) * 0.5D));
        }
        double nx = -dz / len;
        double nz = dx / len;
        double mx = maid.getX();
        double mz = maid.getZ();
        double t = ((mx - a.x) * dx + (mz - a.z) * dz) / (len * len);
        double px = a.x + t * dx;
        double pz = a.z + t * dz;
        double ox = mx - px;
        double oz = mz - pz;
        double side = ox * nx + oz * nz;
        if (Math.abs(side) < 1.0E-7D) {
            // Maid lies on the line: either perpendicular increases distance to both; pick a deterministic side.
            // 女仆在连线上：任一侧都会拉大与两人的距离，取固定一侧。
            side = 1.0D;
        }
        if (side < 0.0D) {
            nx = -nx;
            nz = -nz;
        }
        return new Vec3(nx, 0.0D, nz);
    }

    public static Vec3 awayFrom(EntityMaid maid, Vec3 from) {
        double dx = maid.getX() - from.x;
        double dz = maid.getZ() - from.z;
        double len = Math.hypot(dx, dz);
        if (!Double.isFinite(len) || len < 1.0E-4D) {
            return new Vec3(1.0D, 0.0D, 0.0D);
        }
        return new Vec3(dx / len, 0.0D, dz / len);
    }
}
