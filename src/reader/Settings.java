package reader;

import com.fs.starfarer.api.Global;
import org.json.JSONObject;
import java.util.Locale;

/** Narrator settings, changed in the voice menu and stored in saves/common. */
final class Settings {
    private static final String FILE = "dialogue_reader_settings.json";
    static final String SAMPLE = "Your fleet approaches the station. After a short wait, your connection request is accepted.\n"
            + "\"Comms open, state your request.\"";

    /** Kokoro voices with their quality grade, best first within each group. */
    static final String[][] VOICES = {
            {"af_heart", "US female", "A"}, {"af_bella", "US female", "A-"}, {"bf_emma", "British female", "B-"},
            {"am_michael", "US male", "C+"}, {"am_fenrir", "US male", "C+"}, {"am_puck", "US male", "C+"},
            {"bm_george", "British male", "C"}, {"bm_fable", "British male", "C"},
            {"bm_lewis", "British male", "D+"}, {"am_onyx", "US male", "D"},
    };

    static String voice = "am_michael";
    /** Second voice mixed in, or null for none. */
    static String blend = "bm_george";
    /** Share of the blend voice in percent. */
    static int amount = 50;
    static double speed = 0.95;
    static boolean descriptions = true;
    private static boolean loaded;

    private Settings() {}

    static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            String text = Global.getSettings().readTextFileFromCommon(FILE);
            if (text == null || text.isBlank()) return;
            JSONObject json = new JSONObject(text);
            voice = known(json.optString("voice", voice), voice);
            String b = json.optString("blend", "");
            blend = b.isEmpty() ? null : known(b, blend);
            amount = clamp(json.optInt("amount", amount), 0, 100);
            speed = Math.max(0.5, Math.min(1.5, json.optDouble("speed", speed)));
            descriptions = json.optBoolean("descriptions", descriptions);
        } catch (Exception ex) {
            Global.getLogger(Settings.class).warn("Could not read Dialogue Reader settings, using defaults", ex);
        }
    }

    static void save() {
        try {
            JSONObject json = new JSONObject();
            json.put("voice", voice);
            json.put("blend", blend == null ? "" : blend);
            json.put("amount", amount);
            json.put("speed", speed);
            json.put("descriptions", descriptions);
            Global.getSettings().writeTextFileToCommon(FILE, json.toString(2));
        } catch (Exception ex) {
            Global.getLogger(Settings.class).warn("Could not save Dialogue Reader settings", ex);
        }
    }

    /** Kokoro voice spec: a name, or "main:weight,second:weight". */
    static String voiceSpec() {
        load();
        if (blend == null || blend.equals(voice) || amount == 0) return voice;
        if (amount == 100) return blend;
        return String.format(Locale.ROOT, "%s:%.2f,%s:%.2f", voice, (100 - amount) / 100.0, blend, amount / 100.0);
    }

    static String describe() {
        load();
        String mix = blend == null || amount == 0 ? voice
                : (100 - amount) + " percent " + voice + ", " + amount + " percent " + blend;
        return String.format(Locale.ROOT, "Voice: %s\nSpeed: %.2f\nRead descriptions: %s", mix, speed, descriptions ? "on" : "off");
    }

    static String grade(String id) {
        for (String[] v : VOICES) if (v[0].equals(id)) return v[1] + ", grade " + v[2];
        return "";
    }

    private static String known(String id, String fallback) {
        for (String[] v : VOICES) if (v[0].equals(id)) return id;
        return fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
