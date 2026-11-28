package dev.dbenton.tasplayback.core.replay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Verification data for live sound playback. Counts how many recorded sounds the engine started, and
 * matches the sounds the replayed world tried to play itself (which playback drops) against the recorded
 * ones by (tick, sound event). A high match ratio shows that the world replay reproduces the sounds; the
 * recorded ones are what is heard either way.
 */
public final class SoundReport {
    private final Map<String, Integer> recorded = new HashMap<>();
    private final Map<String, Integer> live = new HashMap<>();
    private int recordedPlays, started, liveSounds;

    private static String key(long tick, String event) { return tick + " " + event; }

    private static void add(Map<String, Integer> m, String k) {
        Integer n = m.get(k);
        m.put(k, n == null ? 1 : n + 1);
    }

    public void recordedPlay(long tick, String event, boolean wasStarted) {
        recordedPlays++;
        if (wasStarted) started++;
        add(recorded, key(tick, event));
    }

    public void liveSound(long tick, String event) {
        liveSounds++;
        add(live, key(tick, event));
    }

    public int recordedPlays() { return recordedPlays; }

    public Map<String, Object> toJson() {
        long matched = 0;
        List<Object> onlyRecorded = new ArrayList<>(), onlyLive = new ArrayList<>();
        for (Map.Entry<String, Integer> e : recorded.entrySet()) {
            Integer l = live.get(e.getKey());
            int both = Math.min(e.getValue(), l == null ? 0 : l);
            matched += both;
            if (e.getValue() > both && onlyRecorded.size() < 20) onlyRecorded.add(e.getKey() + " x" + (e.getValue() - both));
        }
        for (Map.Entry<String, Integer> e : live.entrySet()) {
            Integer r = recorded.get(e.getKey());
            int extra = e.getValue() - Math.min(e.getValue(), r == null ? 0 : r);
            if (extra > 0 && onlyLive.size() < 20) onlyLive.add(e.getKey() + " x" + extra);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("recordedPlays", (long) recordedPlays);
        m.put("startedByEngine", (long) started);
        m.put("liveSoundsDropped", (long) liveSounds);
        m.put("matchedRecordedAndLive", matched);
        m.put("matchRatio", recordedPlays == 0 ? 1.0 : matched / (double) recordedPlays);
        m.put("onlyRecorded", onlyRecorded);
        m.put("onlyLive", onlyLive);
        return m;
    }
}
