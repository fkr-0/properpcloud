from __future__ import annotations

import os
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
WRAPPER = ROOT / "packaging" / "flatpak" / "secret-tool-host"
ATTRIBUTES = ("service", "properpcloud", "key", "pcloud-session")


class FlatpakSecretToolHostTest(unittest.TestCase):
    def run_wrapper(self, *arguments: str) -> tuple[int, list[str]]:
        with tempfile.TemporaryDirectory(prefix="properpcloud-flatpak-secret-") as raw_root:
            root = Path(raw_root)
            captured = root / "captured.txt"
            fake_spawn = root / "flatpak-spawn"
            fake_spawn.write_text(
                "#!/bin/sh\nprintf '%s\\n' \"$@\" > \"$CAPTURED\"\n",
                encoding="utf-8",
            )
            fake_spawn.chmod(0o755)
            environment = os.environ.copy()
            environment.update(PATH=f"{root}:{environment.get('PATH', '')}", CAPTURED=str(captured))
            process = subprocess.run(
                [str(WRAPPER), *arguments], capture_output=True, env=environment, check=False,
            )
            forwarded = captured.read_text(encoding="utf-8").splitlines() if captured.exists() else []
            return process.returncode, forwarded

    def test_forwards_the_vault_contract(self) -> None:
        for arguments in (
            ("--help",),
            ("store", "--label=properpcloud", *ATTRIBUTES),
            ("lookup", *ATTRIBUTES),
            ("clear", *ATTRIBUTES),
        ):
            with self.subTest(arguments=arguments):
                code, forwarded = self.run_wrapper(*arguments)
                self.assertEqual(0, code)
                self.assertEqual(["--host", "--watch-bus", "secret-tool", *arguments], forwarded)

    def test_rejects_everything_else(self) -> None:
        for arguments in (
            (),
            ("search", *ATTRIBUTES),
            ("lookup", "service", "other", "key", "pcloud-session"),
            ("lookup", *ATTRIBUTES, "extra", "value"),
            ("lookup", "service", "properpcloud", "key", "bad key"),
            ("lookup", "service", "properpcloud", "key", ""),
            ("lookup", "service", "properpcloud", "key", "k" * 129),
            ("store", "--label=other", *ATTRIBUTES),
        ):
            with self.subTest(arguments=arguments):
                self.assertEqual((64, []), self.run_wrapper(*arguments))


if __name__ == "__main__":
    unittest.main()
