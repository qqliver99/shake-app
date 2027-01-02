package app.shake.zero;

import android.hardware.*;
import java.util.LinkedList;

/** Three quick snaps of the wrist are a shake. The same rules as public/motion.js. */
class Shaker implements SensorEventListener {
    float force = 12; private final Runnable jolt, go; private float[] g, dir; private long last, quiet; private final LinkedList<Long> run = new LinkedList<Long>();
    Shaker(Runnable jolt, Runnable go) { this.jolt = jolt; this.go = go; }
    @Override public void onAccuracyChanged(Sensor s, int a) {}
    @Override public void onSensorChanged(SensorEvent e) { feel(e.values, System.currentTimeMillis()); }
    void feel(float[] r, long now) {
        float[] v = new float[3]; if (g == null) g = r.clone(); double n = 0, turn = 0; for (int i = 0; i < 3; i++) { g[i] = g[i] * .9f + r[i] * .1f; v[i] = r[i] - g[i]; n += v[i] * v[i]; if (dir != null) turn += v[i] * dir[i]; }
        long since = now - last; boolean turned = dir == null || turn < 0; if (Math.sqrt(n) < force || since < 90 || !turned && since < 250) return;
        dir = v; last = now; while (!run.isEmpty() && now - run.getFirst() >= 1000) run.removeFirst(); run.add(now); jolt.run(); if (run.size() >= 3 && now - quiet > 1200) { run.clear(); quiet = now; go.run(); }
    }
}
