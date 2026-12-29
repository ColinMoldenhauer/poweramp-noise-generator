package at.colin.noise;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** A built-in or user-defined noise, and its settings. */
final class Track {
    static final String PREFS = "settings";
    static final String KEY_CHANGED = "changed";
    private static final String KEY_CUSTOM = "custom";

    private static final String[] IDS = {"white", "pink", "brown", "blue", "violet", "grey", "green"};
    private static final String[] NAMES = {"White noise", "Pink noise", "Brown noise",
            "Blue noise", "Violet noise", "Grey noise", "Green noise"};

    private static final java.util.Map<String, Noise.Source> CACHE = new java.util.HashMap<>();

    final String id;            // file name without .wav
    final String key;           // suffix of the preference keys
    final String name;
    final boolean custom;
    final int slope, low, high; // custom only: dB per octave, Hz, Hz

    private Track(String id, String key, String name, boolean custom, int slope, int low, int high) {
        this.id = id;
        this.key = key;
        this.name = name;
        this.custom = custom;
        this.slope = slope;
        this.low = low;
        this.high = high;
    }

    static Track custom(String id, String name, int slope, int low, int high) {
        return new Track(id, id, name, true, slope, low, high);
    }

    static List<Track> all(Context context) {
        List<Track> tracks = new ArrayList<>();
        for (int i = 0; i < IDS.length; i++) {
            tracks.add(new Track(IDS[i], String.valueOf(i), NAMES[i], false, 0, 0, 0));
        }
        try {
            JSONArray array = new JSONArray(prefs(context).getString(KEY_CUSTOM, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                tracks.add(custom(o.getString("id"), o.getString("name"),
                        o.getInt("slope"), o.getInt("low"), o.getInt("high")));
            }
        } catch (JSONException e) {
            android.util.Log.e("Noise", "cannot read custom noises", e);
        }
        return tracks;
    }

    /** Adds or replaces a custom noise, or removes it if delete is set. */
    static void store(Context context, Track changed, boolean delete) {
        JSONArray array = new JSONArray();
        boolean found = false;
        try {
            for (Track t : all(context)) {
                if (!t.custom) continue;
                if (t.id.equals(changed.id)) {
                    found = true;
                    if (!delete) array.put(changed.json());
                } else {
                    array.put(t.json());
                }
            }
            if (!found && !delete) array.put(changed.json());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        save(prefs(context).edit().putString(KEY_CUSTOM, array.toString()));
    }

    private JSONObject json() throws JSONException {
        return new JSONObject().put("id", id).put("name", name)
                .put("slope", slope).put("low", low).put("high", high);
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, 0);
    }

    static void save(SharedPreferences.Editor editor) {
        editor.putLong(KEY_CHANGED, System.currentTimeMillis()).apply();
    }

    /** White, pink, brown and custom noises are on by default, the other colours off. */
    boolean enabled(Context context) {
        boolean fallback = custom || Integer.parseInt(key) < 3;
        return prefs(context).getBoolean("enabled" + key, fallback);
    }

    void setEnabled(Context context, boolean enabled) {
        save(prefs(context).edit().putBoolean("enabled" + key, enabled));
    }

    /** Length in seconds, 0 = endless. */
    int seconds(Context context) {
        SharedPreferences prefs = prefs(context);
        // "seconds" alone is the single length stored by version 1.5
        int fallback = prefs.getInt("seconds", Noise.DEFAULT_SECONDS);
        return Math.min(prefs.getInt("seconds" + key, fallback), Noise.MAX_SECONDS);
    }

    void setSeconds(Context context, int seconds) {
        save(prefs(context).edit().putInt("seconds" + key, seconds));
    }

    /** May take a moment the first time for noises that are computed as a loop. */
    synchronized Noise.Source source() {
        for (int i = Noise.WHITE; i <= Noise.BROWN; i++) {
            if (!custom && IDS[i].equals(id)) return Noise.basic(i);
        }
        String cacheKey = custom ? slope + "/" + low + "/" + high : id;
        synchronized (CACHE) {
            Noise.Source source = CACHE.get(cacheKey);
            if (source == null) {
                Spectrum.Shape shape;
                if (custom) shape = Spectrum.tilted(slope, low, high);
                else if (id.equals("blue")) shape = Spectrum.tilted(3, 20, 20000);
                else if (id.equals("violet")) shape = Spectrum.tilted(6, 20, 20000);
                else if (id.equals("grey")) shape = Spectrum.grey();
                else shape = Spectrum.green();
                if (CACHE.size() >= 3) CACHE.clear();     // 2 MB each
                source = new Spectrum(shape);
                CACHE.put(cacheKey, source);
            }
            return source;
        }
    }
}
