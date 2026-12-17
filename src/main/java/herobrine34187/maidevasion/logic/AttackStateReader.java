package herobrine34187.maidevasion.logic;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.SpellcasterIllager;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.warden.Warden;

/**
 * Bitfield of readable generic + per-type attack states. Purely reads public state each tick.
 * 可读的通用/按类型攻击状态位域，仅每 tick 读取公开状态。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class AttackStateReader {
    private AttackStateReader() {
    }

    public static int flags(Mob mob) {
        int flags = 0;
        if (mob.isUsingItem()) {
            flags |= 1;
        }
        if (mob.swinging) {
            flags |= 2;
        }
        if (mob instanceof Pillager pillager && pillager.isChargingCrossbow()) {
            flags |= 4;
        }
        if (mob instanceof Creeper creeper && creeper.getSwellDir() > 0) {
            flags |= 8;
        }
        if (mob instanceof Ghast ghast && ghast.isCharging()) {
            flags |= 16;
        }
        if (mob instanceof Vex vex && vex.isCharging()) {
            flags |= 32;
        }
        if (mob.getPose() == Pose.SHOOTING) {
            flags |= 64;
        }
        if (mob instanceof SpellcasterIllager caster && caster.isCastingSpell()) {
            flags |= 128;
        }
        if (mob instanceof Guardian guardian && guardian.hasActiveAttackTarget()) {
            flags |= 256;
        }
        if (mob instanceof Ravager ravager && ravager.getRoarTick() > 0) {
            flags |= 512;
        }
        if (mob instanceof Warden warden && warden.getBrain() != null
                && warden.getBrain().hasMemoryValue(MemoryModuleType.SONIC_BOOM_SOUND_DELAY)) {
            flags |= 1024;
        }
        return flags;
    }
}
