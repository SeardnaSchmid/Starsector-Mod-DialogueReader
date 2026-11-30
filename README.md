# Starsector Dialogue Reader

An English narrator for interactions in Starsector 0.98.5a-RC9 on Linux. New paragraphs of station approaches, descriptions and conversations are read aloud. Response choices, the "You decide to..." heading and the echo of your chosen response stay silent. Selecting a response interrupts the old speech and reads the new text.

| Control | Action |
| --- | --- |
| F8 (campaign map) | Play a voice sample with the current settings |
| F8 (in a dialogue) | Repeat the latest narrated passage |
| Shift+F8 | Stop the current narration |
| Close the dialogue | Stop narration |

## In-game settings

With [LunaLib](https://fractalsoftworks.com/forum/index.php?topic=25658.0) enabled, open its settings menu (main menu, or F3 / Shift+F2 on the campaign map) and select Dialogue Reader. Pick the voice, a second voice to blend in and its share, the speed, and whether station approaches and descriptions are read. Save, close the menu and press **F8** on the campaign map to hear a sample. Changes apply to the next passage. Without LunaLib the mod uses 50 percent `am_michael` + 50 percent `bm_george` at 0.95× speed and reads descriptions.

## Voice

The narrator is [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) (via [kokoro-onnx](https://github.com/thewh1teagle/kokoro-onnx)) with a blend of 50% `am_michael` and 50% `bm_george` at 0.95× speed by default. Pick the voice in the LunaLib settings. `KOKORO_VOICE` and `KOKORO_SPEED` in `speak.py` are only fallbacks. Run `./setup-voices.sh` with `uv` installed to set up the engines and download the voices once (about 420 MB). Narration then works offline. Speech starts after about 2 seconds and synthesis runs at about 3× real time on the CPU.

When Kokoro is unavailable or fails, the helper falls back to Piper's US English Lessac (medium), slowed down for a relaxed delivery, and then to eSpeak NG.

## Requirements

| Needed | For | Arch / Debian package |
| --- | --- | --- |
| Linux with a systemd user session | starting the speech helper | – |
| PulseAudio or PipeWire with `paplay` | audio output | `libpulse` / `pulseaudio-utils` |
| Python 3 at `/usr/bin/python3` | the speech helper and installer | `python` / `python3` |
| `uv` | `setup-voices.sh` (installs Python 3.12, Kokoro, Piper) | `uv` / install from astral.sh |
| `curl` | downloading the Kokoro voices | `curl` |
| eSpeak NG (optional) | last-resort fallback voice | `espeak-ng` |
| Starsector 0.98.5a-RC9 | – | – |
| LunaLib (optional) | in-game voice settings | Starsector mod |
| About 600 MB disk, internet once | Kokoro, Piper and their Python packages | – |

## Install

Run `./setup-voices.sh` once, then run `./install.py` from this folder. For a different installation, pass its directory as the argument. Restart Starsector and load a campaign. The included JAR is ready to use. To rebuild with the Linux game's bundled JDK, run `./build.sh` (optionally with the game directory) before installing.

The installer enables Dialogue Reader in the game's mod list and installs the speech helper (`speak.py`, `kokoro_say.py`) in the mod directory. A systemd user path unit starts that helper when the game writes a new utterance under `saves/common/dialogue_reader.json.data`. The file contains the latest request. Playback uses the user's default audio output. The helper exits after playback and restarts on demand.

To disable narration, uncheck Dialogue Reader in the Starsector launcher. To disable the helper as well, run `systemctl --user disable --now starsector-dialogue-reader.path`. To inspect audio errors, run `journalctl --user -u starsector-dialogue-reader.service -n 25`.

## Coverage

The Java plugin reads labels from the interaction's text panel and narrates new ones (with Read Descriptions off, only while the interaction target has an active person). Option buttons are read only to filter the echoed choice. It compares successive pages to skip previously narrated paragraphs. The scope is campaign interaction dialogs. Standalone Intel screens, combat HUDs, and text drawn directly as graphics require other readers.
