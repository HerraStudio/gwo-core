package com.sgr792.gwo.client.render.fx;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** Birth positions never follow subsequent weapon poses; simulation uses game time, not frames. */
public final class HeatParticleTrail {
    public static final int LIMIT = 160;
    public record Particle(Vector3d origin, Vector3f velocity, double born, float life,
                           float size, float opacity, float rotation) {
        public Vector3d position(double now) {
            double t=Math.max(0,now-born);
            return new Vector3d(origin).add(velocity.x*t, velocity.y*t+.025*t*t,velocity.z*t);
        }
        public float alpha(double now) {
            float a=(float)Math.max(0,Math.min(1,(now-born)/life));
            return opacity*Math.min(1,a*7)*(1-a)*(1-a);
        }
    }
    public final List<Particle> particles = new ArrayList<>();
    private long smokeStep = Long.MIN_VALUE;
    public void update(double now, float heat,
                       List<Vector3d> origins, List<Vector3f> outward, float smokeSize) {
        particles.removeIf(p -> now < p.born || now-p.born >= p.life);
        long step=(long)Math.floor(now*7);
        boolean smoke=heat>.08F && step!=smokeStep;
        smokeStep=step;
        for(int i=0;i<origins.size();i++) {
            Vector3f normal=outward.get(i);
            if(smoke && Math.floorMod(step+i,2)==0) {
                float seed=(float)Math.floorMod(step*23+i*47,991)*.017F;
                Vector3f v=new Vector3f(normal).mul(.024F).add((float)Math.sin(seed)*.008F,.035F,(float)Math.cos(seed)*.008F);
                add(new Particle(new Vector3d(origins.get(i)),v,now,1.05F,
                        smokeSize*.90F,.65F*(.3F+.7F*heat),seed));
            }
        }
    }
    private void add(Particle p) { if(particles.size()>=LIMIT)particles.removeFirst(); particles.add(p); }
}
