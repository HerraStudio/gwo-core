package com.sgr792.gwo.content;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

/** Content-authored cumulative phase, in seconds of the loop clip per action second. */
public record AnimationLoopSettings(String clip, List<String> bones, Map<String, PhaseCurve> drivers) {
    public static Map<String, AnimationLoopSettings> parse(JsonObject object) {
        Map<String, AnimationLoopSettings> result = new LinkedHashMap<>();
        object.entrySet().forEach(entry -> {
            JsonObject loop = entry.getValue().getAsJsonObject();
            String clip = loop.get("clip").getAsString();
            var bones = new java.util.ArrayList<String>();
            loop.getAsJsonArray("bone_mask").forEach(v -> bones.add(v.getAsString()));
            if (clip.isBlank() || bones.isEmpty() || bones.stream().anyMatch(String::isBlank))
                throw new IllegalArgumentException("Persistent loop needs a clip and explicit bone mask");
            Map<String, PhaseCurve> drivers = new LinkedHashMap<>();
            loop.getAsJsonObject("drivers").entrySet().forEach(driver -> {
                var rows = driver.getValue().getAsJsonArray();
                double[] times = new double[rows.size()], phases = new double[rows.size()];
                for (int i = 0; i < rows.size(); i++) {
                    var row = rows.get(i).getAsJsonArray();
                    if (row.size() != 2) throw new IllegalArgumentException("Loop phase row must be [time, phase]");
                    times[i] = row.get(0).getAsDouble(); phases[i] = row.get(1).getAsDouble();
                }
                drivers.put(driver.getKey(), new PhaseCurve(times, phases));
            });
            result.put(entry.getKey(), new AnimationLoopSettings(clip, List.copyOf(bones), Map.copyOf(drivers)));
        });
        return Map.copyOf(result);
    }

    public static final class PhaseCurve {
        private final double[] times, phases;
        public PhaseCurve(double[] times, double[] phases) {
            if (times.length < 2 || times.length != phases.length || times[0] != 0 || phases[0] != 0)
                throw new IllegalArgumentException("Loop phase curve must start at [0, 0]");
            for (int i = 0; i < times.length; i++) {
                if (!Double.isFinite(times[i]) || !Double.isFinite(phases[i]) || phases[i] < 0
                        || (i > 0 && (times[i] <= times[i-1] || phases[i] < phases[i-1])))
                    throw new IllegalArgumentException("Loop phase curve must be finite and monotonic");
            }
            this.times = times.clone(); this.phases = phases.clone();
        }
        public double phase(double time) {
            if (time <= 0) return 0;
            int i = java.util.Arrays.binarySearch(times, time);
            if (i >= 0) return phases[i];
            i = -i - 1;
            if (i == times.length) return phases[phases.length-1];
            double t = (time-times[i-1])/(times[i]-times[i-1]);
            return phases[i-1] + t*(phases[i]-phases[i-1]);
        }
    }
}
