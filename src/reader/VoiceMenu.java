package reader;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import org.lwjgl.input.Keyboard;
import java.util.Locale;
import java.util.Map;

/** In-game voice settings with real buttons, opened with F8 on the campaign map. */
class VoiceMenu implements InteractionDialogPlugin {
    private enum Page { MAIN, VOICE, BLEND }
    private static final String TRY = "try", VOICE = "voice", BLEND = "blend", LESS = "less", MORE = "more",
            SLOWER = "slower", FASTER = "faster", DESCRIPTIONS = "descriptions", BACK = "back", DONE = "done",
            PICK = "pick:", MIX = "mix:";

    private InteractionDialogAPI dialog;

    @Override public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        Settings.load();
        dialog.getTextPanel().addPara("Dialogue Reader narrator settings. Choosing a voice plays a sample.");
        show(Page.MAIN);
    }

    private void show(Page page) {
        OptionPanelAPI options = dialog.getOptionPanel();
        options.clearOptions();
        switch (page) {
            case MAIN -> {
                dialog.getTextPanel().addPara(Settings.describe());
                options.addOption("Try voice", TRY);
                options.addOption("Choose voice (" + Settings.voice + ")", VOICE);
                options.addOption("Blend with (" + (Settings.blend == null ? "none" : Settings.blend) + ")", BLEND);
                if (Settings.blend != null) {
                    options.addOption("Less blend (" + Settings.amount + " percent)", LESS);
                    options.addOption("More blend (" + Settings.amount + " percent)", MORE);
                }
                options.addOption(String.format(Locale.ROOT, "Slower (%.2f)", Settings.speed), SLOWER);
                options.addOption(String.format(Locale.ROOT, "Faster (%.2f)", Settings.speed), FASTER);
                options.addOption("Read descriptions: " + (Settings.descriptions ? "on" : "off"), DESCRIPTIONS);
                options.addOption("Done", DONE);
                options.setShortcut(DONE, Keyboard.KEY_ESCAPE, false, false, false, true);
            }
            case VOICE, BLEND -> {
                if (page == Page.BLEND) options.addOption("None", MIX);
                for (String[] v : Settings.VOICES) {
                    String label = v[0] + " (" + v[1] + ", grade " + v[2] + ")";
                    options.addOption(label, (page == Page.VOICE ? PICK : MIX) + v[0]);
                }
                options.addOption("Back", BACK);
                options.setShortcut(BACK, Keyboard.KEY_ESCAPE, false, false, false, true);
            }
        }
    }

    @Override public void optionSelected(String text, Object data) {
        if (!(data instanceof String choice)) return;
        if (choice.equals(DONE)) {
            dialog.dismiss();
            return;
        }
        Page next = Page.MAIN;
        boolean sample = true;
        switch (choice) {
            case TRY -> {}
            case VOICE -> { next = Page.VOICE; sample = false; }
            case BLEND -> { next = Page.BLEND; sample = false; }
            case LESS -> Settings.amount = Math.max(0, Settings.amount - 10);
            case MORE -> Settings.amount = Math.min(100, Settings.amount + 10);
            case SLOWER -> Settings.speed = Math.max(0.5, Math.round((Settings.speed - 0.05) * 100) / 100.0);
            case FASTER -> Settings.speed = Math.min(1.5, Math.round((Settings.speed + 0.05) * 100) / 100.0);
            case DESCRIPTIONS -> { Settings.descriptions = !Settings.descriptions; sample = false; }
            case BACK -> sample = false;
            default -> {
                if (choice.startsWith(PICK)) Settings.voice = choice.substring(PICK.length());
                else if (choice.startsWith(MIX)) {
                    String id = choice.substring(MIX.length());
                    Settings.blend = id.isEmpty() ? null : id;
                }
            }
        }
        Settings.save();
        if (sample) DialogueReader.publish(Settings.SAMPLE);
        dialog.getTextPanel().clear();
        show(next);
    }

    @Override public void optionMousedOver(String text, Object data) {}
    @Override public void advance(float amount) {}
    @Override public void backFromEngagement(EngagementResultAPI result) {}
    @Override public Object getContext() { return null; }
    @Override public Map<String, MemoryAPI> getMemoryMap() { return null; }
}
