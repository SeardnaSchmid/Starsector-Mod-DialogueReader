package reader;

import com.fs.starfarer.api.Global;
import java.util.Locale;

/** Narrator settings from LunaLib's in-game menu, with defaults when LunaLib is not enabled. */
final class Settings {
    static final String MOD_ID = "starsector_dialogue_reader";
    private static final String DEFAULT_VOICE = "af_heart";
    private static final String DEFAULT_BLEND = "af_bella";
    private static final int DEFAULT_BLEND_AMOUNT = 30;
    static final String SAMPLE = "Your fleet approaches the station. After a short wait, your connection request is accepted.\n"
            + "\"Comms open, state your request.\"";

    private Settings() {}

    private static boolean luna() {
        return Global.getSettings().getModManager().isModEnabled("lunalib");
    }

    /** Kokoro voice spec: a name, or "main:weight,second:weight". */
    static String voice() {
        String main = DEFAULT_VOICE, blend = DEFAULT_BLEND;
        int amount = DEFAULT_BLEND_AMOUNT;
        if (luna()) {
            main = orElse(Luna.string("dr_voice"), main);
            blend = orElse(Luna.string("dr_blendVoice"), blend);
            Integer value = Luna.integer("dr_blendAmount");
            if (value != null) amount = Math.max(0, Math.min(100, value));
        }
        if (blend.equalsIgnoreCase("None") || blend.equals(main) || amount == 0) return main;
        if (amount == 100) return blend;
        return String.format(Locale.ROOT, "%s:%.2f,%s:%.2f", main, (100 - amount) / 100.0, blend, amount / 100.0);
    }

    static double speed() {
        Double value = luna() ? Luna.number("dr_speed") : null;
        return value == null ? 1.0 : Math.max(0.5, Math.min(1.5, value));
    }

    static boolean descriptions() {
        Boolean value = luna() ? Luna.bool("dr_descriptions") : null;
        return value == null || value;
    }

    /** Speak the test text with the chosen voice whenever Dialogue Reader's settings are saved. */
    static void listenForTest() {
        Luna.listen();
    }

    private static String orElse(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.strip();
    }

    /** Separate class so LunaLib is only loaded when it is enabled. */
    private static final class Luna {
        static String string(String id) { return lunalib.lunaSettings.LunaSettings.getString(MOD_ID, id); }
        static Integer integer(String id) { return lunalib.lunaSettings.LunaSettings.getInt(MOD_ID, id); }
        static Double number(String id) { return lunalib.lunaSettings.LunaSettings.getDouble(MOD_ID, id); }
        static Boolean bool(String id) { return lunalib.lunaSettings.LunaSettings.getBoolean(MOD_ID, id); }

        static void listen() {
            var log = Global.getLogger(Settings.class);
            lunalib.lunaSettings.LunaSettings.addSettingsListener(modId -> {
                if (!MOD_ID.equals(modId)) return;
                boolean speak = !Boolean.FALSE.equals(bool("dr_testOnSave"));
                log.info("Dialogue Reader settings saved; voice " + voice() + ", speed " + speed() + (speak ? ", speaking sample" : ""));
                if (speak) DialogueReader.publish(SAMPLE);
            });
            log.info("Dialogue Reader listens for LunaLib settings changes");
        }
    }
}
