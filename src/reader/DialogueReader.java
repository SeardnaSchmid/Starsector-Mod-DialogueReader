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
import java.util.List;
import java.util.UUID;

public class DialogueReader extends BaseModPlugin {
    @Override public void onGameLoad(boolean newGame) {
        Global.getSector().addTransientScript(new Narration());
    }

    private record Page(List<String> prose, List<String> choices) {
        static Page read(InteractionDialogAPI dialog) {
            var prose = new ArrayList<String>();
            var choices = new ArrayList<String>();
            if (dialog.getTextPanel() instanceof UIPanelAPI panel) collect(panel, prose, false);
            if (dialog.getOptionPanel() instanceof UIPanelAPI panel) collect(panel, choices, true);
            return new Page(prose, choices);
        }

        private static void collect(UIComponentAPI node, List<String> result, boolean buttons) {
            String text = null;
            if (buttons && node instanceof ButtonAPI button) {
                text = button.getText();
                if (text != null && !text.isBlank() && !button.isEnabled()) text += " (unavailable)";
            } else if (!buttons && node instanceof LabelAPI label) {
                text = label.getText();
            } else if (node instanceof ScrollPanelAPI scroll && scroll.getContentContainer() != null) {
                collect(scroll.getContentContainer(), result, buttons);
            } else if (node instanceof UIPanelAPI panel) {
                for (UIComponentAPI child : panel.getChildrenCopy2()) collect(child, result, buttons);
            }
            if (text != null && !text.isBlank()) result.add(text.strip());
        }
    }

    private static class Narration implements EveryFrameScript {
        /** false: narrate only while talking to a person; true: also station approaches and descriptions. */
        private static final boolean NARRATE_DESCRIPTIONS = true;
        private InteractionDialogAPI active;
        private Page last, candidate;
        private long nextPoll;
        private boolean keyDown;
        private String replay = "";
        private boolean warned;

        @Override public boolean isDone() { return false; }
        @Override public boolean runWhilePaused() { return true; }

        @Override public void advance(float amount) {
            InteractionDialogAPI dialog = Global.getSector().getCampaignUI().getCurrentInteractionDialog();
            if (dialog != active) {
                if (active != null) publish("");
                active = dialog;
                candidate = last = null;
                replay = "";
                nextPoll = 0;
            }
            if (dialog == null) return;
            boolean pressed = Keyboard.isKeyDown(Keyboard.KEY_F8);
            if (pressed && !keyDown) {
                boolean stop = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
                publish(stop ? "" : replay);
            }
            keyDown = pressed;
            long now = System.nanoTime();
            if (now < nextPoll) return;
            nextPoll = now + 100_000_000L;
            Page page = Page.read(dialog);
            // Wait for the text and buttons to settle across two frames.
            if (!page.equals(candidate)) { candidate = page; return; }
            if (page.equals(last)) return;
            int common = 0;
            if (last != null) {
                while (common < last.prose.size() && common < page.prose.size()
                        && last.prose.get(common).equals(page.prose.get(common))) common++;
            }
            List<String> lines = new ArrayList<>(page.prose.subList(common, page.prose.size()));
            // The text panel echoes the chosen response; skip it.
            if (last != null) lines.removeIf(line -> isEcho(line, last.choices));
            Page previous = last;
            last = page;
            if (lines.isEmpty() || !(NARRATE_DESCRIPTIONS || inConversation(dialog))) return;
            String speech = String.join("\n", lines);
            if (publish(speech)) {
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

        private static boolean isEcho(String line, List<String> choices) {
            for (String choice : choices) {
                String plain = choice.replace(" (unavailable)", "").replaceAll("\\s*\\[[^\\]]*\\]$", "");
                if (line.equals(plain)) return true;
            }
            return false;
        }

        private boolean publish(String text) {
            try {
                JSONObject request = new JSONObject();
                request.put("id", UUID.randomUUID().toString());
                request.put("text", text);
                Global.getSettings().writeTextFileToCommon("dialogue_reader.json", request.toString());
                warned = false;
                return true;
            } catch (Exception ex) {
                if (!warned) Global.getLogger(DialogueReader.class).warn("Could not send dialogue to the speech helper", ex);
                warned = true;
                return false;
            }
        }
    }
}
