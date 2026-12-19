package com.dishanhai.gt_shanhai.client.renderer;

import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Per-platform player contacts. The shader budget is four current feet and four independently fading waves. */
public final class DeckContacts {
    private record Step(float x, float z, double time, float strength) {}
    private final Map<Integer, Step> previous = new HashMap<>();
    private final ArrayDeque<Step> waves = new ArrayDeque<>();
    private final Matrix4f feet = new Matrix4f(), pulses = new Matrix4f();
    private double now = -1;
    private int count;
    private boolean reduced;

    public void begin(double time, boolean reduced) {
        if (time < now || time - now > 32 || reduced) {
            previous.clear();
            waves.clear();
        }
        this.reduced = reduced;
        now = time;
        count = 0;
        feet.zero();
        pulses.zero();
    }

    public void touch(int id, float x, float z) {
        if (count >= 4) return;
        feet.setColumn(count++, new Vector4f(x, z, 1, 0));
        if (reduced) return;
        Step old = previous.get(id);
        if (old == null || Math.hypot(x - old.x, z - old.z) >= .61 && now - old.time >= 3) {
            var step = new Step(x, z, now, old == null ? 1 : .42f);
            pulse(step);
            previous.put(id, step);
        }
    }

    private void pulse(Step step) {
        if (waves.size() == 4) waves.removeFirst();
        waves.addLast(step);
    }

    public void finish(Set<Integer> grounded) {
        previous.entrySet().removeIf(entry -> {
            if (grounded.contains(entry.getKey())) return false;
            var last = entry.getValue();
            pulse(new Step(last.x, last.z, now, .54f));
            return true;
        });
        while (!waves.isEmpty() && now - waves.getFirst().time >= 31.4) waves.removeFirst();
        int column = 0;
        for (var wave : waves) {
            float age = (float) ((now - wave.time) / 20.);
            float fade = (float) Math.pow(Math.max(0, 1-age/1.57f), 1.35);
            pulses.setColumn(column++, new Vector4f(wave.x, wave.z, .24f+age*(wave.strength == 1 ? 2.94f : 1.93f),
                    wave.strength * fade));
        }
    }

    public void bind(ShaderInstance shader) {
        shader.safeGetUniform("Feet").set(feet);
        shader.safeGetUniform("Waves").set(pulses);
    }

    public int waveCount() { return waves.size(); }
    public int footCount() { return count; }
}
