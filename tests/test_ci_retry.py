import os
import subprocess
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
RETRY_SCRIPT = ROOT / "scripts" / "retry-transient-command.sh"
DRIVER = textwrap.dedent(
    """\
    import pathlib
    import sys

    counter = pathlib.Path(sys.argv[1])
    attempt = int(counter.read_text()) + 1 if counter.exists() else 1
    counter.write_text(str(attempt))
    print(sys.argv[2], flush=True)
    raise SystemExit(17 if attempt <= int(sys.argv[3]) else 0)
    """
)


class TransientCiRetryTest(unittest.TestCase):
    def run_scenario(self, message: str, fail_until: int):
        with tempfile.TemporaryDirectory() as directory:
            counter = Path(directory) / "attempts"
            environment = os.environ.copy()
            environment["PROPERPCLOUD_CI_RETRY_DELAY_SECONDS"] = "0"
            completed = subprocess.run(
                [
                    "bash", str(RETRY_SCRIPT), sys.executable, "-c",
                    DRIVER, str(counter), message, str(fail_until),
                ],
                cwd=ROOT,
                env=environment,
                capture_output=True,
                text=True,
                timeout=15,
                check=False,
            )
            return completed, int(counter.read_text())

    def test_success_runs_once(self):
        completed, attempts = self.run_scenario("success", fail_until=0)
        self.assertEqual(0, completed.returncode)
        self.assertEqual(1, attempts)

    def test_deterministic_failure_is_not_retried(self):
        completed, attempts = self.run_scenario("Assertion failed", fail_until=9)
        self.assertEqual(17, completed.returncode)
        self.assertEqual(1, attempts)

    def test_maven_rate_limit_is_retried_until_success(self):
        completed, attempts = self.run_scenario(
            "Received status code 429 from server: Too Many Requests",
            fail_until=1,
        )
        self.assertEqual(0, completed.returncode)
        self.assertEqual(2, attempts)

    def test_transient_503_has_bounded_retries_and_keeps_exit_code(self):
        completed, attempts = self.run_scenario("HTTP/2 503 Service Unavailable", fail_until=9)
        self.assertEqual(17, completed.returncode)
        self.assertEqual(3, attempts)


if __name__ == "__main__":
    unittest.main()
