# Starsector Dialogue Reader

An English speech mod for station interactions and campaign mission dialogue in Starsector 0.98.5a-RC9 on Linux. Opening an interaction reads its paragraphs followed by the numbered response choices. Selecting a response interrupts the old speech and reads the new text. Disabled buttons are announced as unavailable.

| Control | Action |
| --- | --- |
| F8 | Repeat the latest narrated passage and choices |
| Shift+F8 | Stop the current narration |
| Close the dialogue | Stop narration |

## Voice

The preferred voice is Piper’s US English Lessac (medium). Run `./setup-piper.sh` with `uv` installed to set up the local engine and download the voice once. Narration then works offline. The helper uses eSpeak NG when Piper or its model is unavailable. F8 and Shift+F8 work with either engine.

[Piper](https://github.com/OHF-Voice/piper1-gpl) · [Lessac model card](https://huggingface.co/rhasspy/piper-voices/blob/main/en/en_US/lessac/medium/MODEL_CARD)

## Install

Requires Python 3, eSpeak NG, paplay, a PulseAudio-compatible audio server, and a systemd user session. Run `./install.py` from this folder. For a different installation, pass its directory as the argument. Restart Starsector and load a campaign. The included JAR is ready to use. To rebuild with the Linux game's bundled JDK, run `./build.sh` (optionally with the game directory) before installing.

The installer enables Dialogue Reader in the game's mod list and installs the speech helper in the mod directory. A systemd user path unit starts that helper when the game writes a new utterance under `saves/common/dialogue_reader.json.data`. The file contains the latest request. Playback uses the user's default audio output. The helper exits after playback and restarts on demand.

To disable narration, uncheck Dialogue Reader in the Starsector launcher. To disable the helper as well, run `systemctl --user disable --now starsector-dialogue-reader.path`. To inspect audio errors, run `journalctl --user -u starsector-dialogue-reader.service -n 25`.

## Coverage

The Java plugin reads labels from the interaction's text panel and buttons from the option panel, including their enabled state. It compares successive pages to skip previously narrated paragraphs. The scope is campaign interaction dialogs. Standalone Intel screens, combat HUDs, and text drawn directly as graphics require other readers.
