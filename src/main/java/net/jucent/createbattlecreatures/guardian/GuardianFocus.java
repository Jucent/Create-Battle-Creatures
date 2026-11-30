package net.jucent.createbattlecreatures.guardian;

import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class GuardianFocus {
    public static final int WINDUP_TICKS = 160;
    public static final int RECOVERY_TICKS = 24;
    public static final int CRUISE_HEIGHT = 18;
    public static final int RANGE = 40;
    public static final float DAMAGE = 48;
    private static final class Particles {
        private static final DustParticleOptions SEARCH = new DustParticleOptions(new Vector3f(1f, .72f, .24f), 1f);
        private static final DustParticleOptions LOCK = new DustParticleOptions(new Vector3f(1f, .16f, .16f), 1f);
        private static final DustParticleOptions BURST = new DustParticleOptions(new Vector3f(1f, .32f, .24f), 2f);
    }

    private UUID target;
    private long started;
    private long lastTick;
    static final int OCCLUSION_GRACE=12;

    public void reset() { target = null; }
    public boolean holds(UUID next,long tick){return next.equals(target)&&tick-lastTick<=OCCLUSION_GRACE+1;}
    public void pause(UUID next,long tick){if(!holds(next,tick))reset();}
    public void suspend(UUID next,long tick){
        if(!next.equals(target)){reset();return;}
        if(tick>lastTick){started+=tick-lastTick;lastTick=tick;}
    }

    public boolean advance(UUID next, boolean visible, long tick) {return advance(next,visible,tick,WINDUP_TICKS);}
    public boolean advance(UUID next, boolean visible, long tick,int duration) {
        if (!visible) {
            reset();
            return false;
        }
        if (!holds(next,tick) || tick<=lastTick) {
            target = next;
            started = tick;
        }else started+=tick-lastTick-1;
        lastTick = tick;
        if (tick - started < duration) return false;
        reset();
        return true;
    }

    public float progress(int duration){return target==null?0:Math.min(1,(float)(lastTick-started)/duration);}
    public float progress() {
        return target == null ? 0 : (float)(lastTick - started) / WINDUP_TICKS;
    }

    public void preview(ServerLevel level, Vec3 origin, Vec3 aim, boolean locked) {
        double phase = level.getGameTime() * .2;
        double spread = locked ? 1.8 * (1 - progress()) : 3;
        Vec3 side = aim.subtract(origin).cross(new Vec3(0, 1, 0)).normalize();
        if (side.lengthSqr() < .001) side = new Vec3(1, 0, 0);
        Vec3 up = side.cross(aim.subtract(origin)).normalize();
        for (int ray = 0; ray < 3; ray++) {
            double angle = phase * (1 + ray * .14) + ray * Math.PI * 2 / 3;
            Vec3 end = aim.add(side.scale(Math.cos(angle) * spread)).add(up.scale(Math.sin(angle) * spread));
            line(level, origin, end, locked ? Particles.LOCK : Particles.SEARCH, 6);
        }
    }

    public void burst(ServerLevel level, Vec3 origin, Vec3 aim) {
        line(level, origin, aim, Particles.BURST, 20);
        level.sendParticles(ParticleTypes.FLASH, aim.x, aim.y, aim.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.CRIT, aim.x, aim.y, aim.z, 12, .35, .35, .35, .2);
    }

    private static void line(ServerLevel level, Vec3 start, Vec3 end, DustParticleOptions dust, int points) {
        for (int i = 1; i <= points; i++) {
            Vec3 at = start.lerp(end, (double)i / points);
            level.sendParticles(dust, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }
}
