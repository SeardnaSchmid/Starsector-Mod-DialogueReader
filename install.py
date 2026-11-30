#!/usr/bin/env python3
"""Install the game mod and start its on-demand Linux speech helper."""
import argparse
import json
import os
import shutil
import subprocess
import tempfile
from pathlib import Path


def atomic_write(path, data):
    with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as out:
        temp = Path(out.name)
        try:
            out.write(data)
            out.flush()
            os.replace(temp, path)
        finally:
            temp.unlink(missing_ok=True)


def systemd_arg(path):
    return '"' + str(path).replace('\\', '\\\\').replace('"', '\\"').replace('%', '%%').replace('$', '$$') + '"'


def install(game):
    project = Path(__file__).resolve().parent
    if not (game / "starfarer.api.jar").is_file():
        raise SystemExit(f"Could not find Starsector in {game}")
    for tool in ("espeak-ng", "paplay", "systemctl"):
        if not shutil.which(tool):
            raise SystemExit(f"Missing dependency: {tool}")
    subprocess.run(["systemctl", "--user", "show-environment"], stdout=subprocess.DEVNULL, check=True)
    mods = game / "mods"
    enabled = mods / "enabled_mods.json"
    config = json.loads(enabled.read_text()) if enabled.exists() else {"enabledMods": []}
    target = mods / "DialogueReader"
    target.mkdir(exist_ok=True)
    (target / "jars").mkdir(exist_ok=True)
    for name in ("mod_info.json", "jars/dialogue-reader.jar", "speak.py", "kokoro_say.py"):
        atomic_write(target / name, (project / name).read_bytes())
    # Settings moved from LunaLib to the in-game voice menu.
    (target / "data" / "config" / "LunaSettings.csv").unlink(missing_ok=True)
    common = game / "saves" / "common"
    common.mkdir(parents=True, exist_ok=True)
    request = common / "dialogue_reader.json.data"
    units = Path(os.environ.get("XDG_CONFIG_HOME", Path.home() / ".config")) / "systemd" / "user"
    units.mkdir(parents=True, exist_ok=True)
    service = ("[Unit]\nDescription=Speak Starsector dialogue\n\n[Service]\nType=exec\n"
               f"ExecStart=/usr/bin/python3 {systemd_arg(target / 'speak.py')} {systemd_arg(request)} %t/starsector-dialogue-reader.cursor\n")
    watcher = ("[Unit]\nDescription=Watch Starsector dialogue\n\n[Path]\n"
               f"PathChanged={str(request).replace('%', '%%')}\n\n[Install]\nWantedBy=default.target\n")
    atomic_write(units / "starsector-dialogue-reader.service", service.encode())
    atomic_write(units / "starsector-dialogue-reader.path", watcher.encode())
    subprocess.run(["systemctl", "--user", "daemon-reload"], check=True)
    subprocess.run(["systemctl", "--user", "enable", "--now", "starsector-dialogue-reader.path"], check=True)
    if "starsector_dialogue_reader" not in config["enabledMods"]:
        config["enabledMods"].append("starsector_dialogue_reader")
        atomic_write(enabled, (json.dumps(config, indent=2) + "\n").encode())
    print(f"Installed Dialogue Reader in {target}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("game", type=Path, nargs="?", default=Path.home() / "Games" / "starsector")
    install(parser.parse_args().game.expanduser().resolve())
