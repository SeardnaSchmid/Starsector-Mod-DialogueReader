package reader;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.ui.*;
import org.json.JSONObject;
import org.lwjgl.input.Keyboard;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class DialogueReader extends BaseModPlugin {
    @Override public void onGameLoad(boolean newGame) {
        Settings.load();
        Global.getSector().addTransientScript(new Narration());
    }

    private static boolean warned;

    /** Hand text to the speech helper with the current voice settings. Empty text stops speech. */
    static boolean publish(String text) {
        try {
            JSONObject request = new JSONObject();
            request.put("id", UUID.randomUUID().toString());
            request.put("text", text);
            request.put("voice", Settings.voiceSpec());
            request.put("speed", Settings.speed);
            Global.getSettings().writeTextFileToCommon("dialogue_reader.json", request.toString());
            warned = false;
            return true;
        } catch (Exception ex) {
            if (!warned) Global.getLogger(DialogueReader.class).warn("Could not send dialogue to the speech helper", ex);
            warned = true;
            return false;
        }
    }

    private record Page(List<String> prose, List<String> choices) {
        static Page read(InteractionDialogAPI dialog) {
            var prose = new ArrayList<String>();
            var choices = new ArrayList<String>();
            Object options = dialog.getOptionPanel();
            if (dialog.getTextPanel() instanceof UIPanelAPI panel) collect(panel, prose, false, options);
            if (options instanceof UIPanelAPI panel) collect(panel, choices, true, null);
            return new Page(prose, choices);
        }

        private static void collect(UIComponentAPI node, List<String> result, boolean buttons, Object skip) {
            // Never read the option list or any button as prose, even if it sits inside the text panel.
            if (node == skip || (!buttons && node instanceof ButtonAPI)) return;
            String text = null;
            if (buttons && node instanceof ButtonAPI button) {
                text = button.getText();
                if (text != null && !text.isBlank() && !button.isEnabled()) text += " (unavailable)";
            } else if (!buttons && node instanceof LabelAPI label) {
                text = label.getText();
            } else if (node instanceof ScrollPanelAPI scroll && scroll.getContentContainer() != null) {
                collect(scroll.getContentContainer(), result, buttons, skip);
            } else if (node instanceof UIPanelAPI panel) {
                for (UIComponentAPI child : panel.getChildrenCopy2()) collect(child, result, buttons, skip);
            }
            if (text != null && !text.isBlank()) result.add(text.strip());
        }
    }

    private static class Narration implements EveryFrameScript {
        private InteractionDialogAPI active;
        private Page last, candidate;
        private long nextPoll;
        private boolean keyDown;
        private String replay = "";
        /** Every response choice shown in this dialog, normalized, to drop their echoes. */
        private final Set<String> choices = new HashSet<>();

        @Override public boolean isDone() { return false; }
        @Override public boolean runWhilePaused() { return true; }

        @Override public void advance(float amount) {
            var ui = Global.getSector().getCampaignUI();
            InteractionDialogAPI dialog = ui.getCurrentInteractionDialog();
            // The voice menu is not narrated; its samples must not be stopped either.
            if (dialog != null && dialog.getPlugin() instanceof VoiceMenu) dialog = null;
            // F8: on the campaign map opens the voice menu; in a dialog repeats, Shift+F8 stops.
            boolean pressed = Keyboard.isKeyDown(Keyboard.KEY_F8);
            boolean press = pressed && !keyDown;
            keyDown = pressed;
            if (press && ui.getCurrentInteractionDialog() == null && !ui.isShowingDialog() && !ui.isShowingMenu()) {
                ui.showInteractionDialog(new VoiceMenu(), Global.getSector().getPlayerFleet());
            }
            if (dialog != active) {
                if (active != null) DialogueReader.publish("");
                active = dialog;
                candidate = last = null;
                replay = "";
                choices.clear();
                nextPoll = 0;
            }
            if (dialog == null) return;
            if (press) {
                boolean stop = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
                DialogueReader.publish(stop ? "" : replay);
            }
            long now = System.nanoTime();
            if (now < nextPoll) return;
            nextPoll = now + 100_000_000L;
            Page page = Page.read(dialog);
            // Wait for the text and buttons to settle across two frames.
            if (!page.equals(candidate)) { candidate = page; return; }
            if (page.equals(last)) return;
            for (String choice : page.choices) choices.add(normalize(choice));
            int common = 0;
            if (last != null) {
                while (common < last.prose.size() && common < page.prose.size()
                        && last.prose.get(common).equals(page.prose.get(common))) common++;
            }
            List<String> lines = new ArrayList<>(page.prose.subList(common, page.prose.size()));
            // The text panel echoes the chosen response and may head the list with "You decide to..."; skip both.
            lines.removeIf(line -> choices.contains(normalize(line)) || normalize(line).startsWith("you decide to"));
            Page previous = last;
            last = page;
            if (lines.isEmpty() || !(Settings.descriptions || inConversation(dialog))) return;
            String speech = String.join("\n", lines);
            if (DialogueReader.publish(speech)) {
                replay = speech;
            } else {
                last = previous;
                nextPoll = now + 2_000_000_000L;
            }
        }

        private static boolean inConversation(InteractionDialogAPI dialog) {
            SectorEntityToken target = dialog.getInteractionTarget();
            return target != null && target.getActivePerson() != null;
        }

        /** Compare choices and echoes without numbering, hotkeys, quotes, case or spacing. */
        private static String normalize(String text) {
            return text.replace(" (unavailable)", "")
                    .replaceAll("^\\s*\\d+\\.\\s*", "")
                    .replaceAll("\\s*\\[[^\\]]*\\]\\s*$", "")
                    .replaceAll("[\"“”']", "")
                    .replaceAll("\\s+", " ")
                    .strip().toLowerCase(Locale.ROOT);
        }
    }
}
