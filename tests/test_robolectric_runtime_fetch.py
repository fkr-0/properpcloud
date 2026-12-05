import hashlib
import os
import subprocess
import tempfile
import textwrap
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
FETCH_SCRIPT = ROOT / "scripts" / "fetch-robolectric-runtime.sh"
FAKE_JAR = b"fake Robolectric runtime for offline CI download tests"
FAKE_ARIA2 = textwrap.dedent(
    """\
    #!/usr/bin/env python3
    import os
    import pathlib
    import sys

    args = sys.argv[1:]
    url = args[-1]
    pathlib.Path(os.environ["FAKE_ARIA2_LOG"]).open("a").write(url + "\\n")
    primary = "repo.maven.apache.org" in url
    mode = os.environ["FAKE_ARIA2_MODE"]
    if mode == "both-fail" or (primary and mode == "first-fail") or (mode == "central-fail" and "storage-download.googleapis.com" not in url):
        raise SystemExit(3)
    payload = b"invalid payload" if primary and mode == "first-invalid" else (
        b"fake Robolectric runtime for offline CI download tests"
    )
    destination = pathlib.Path(args[args.index("--dir") + 1]) / args[args.index("--out") + 1]
    destination.write_bytes(payload)
    """
)


class RobolectricRuntimeFetchTest(unittest.TestCase):
    def run_scenario(self, mode: str):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            shim = root / "aria2c"
            shim.write_text(FAKE_ARIA2)
            shim.chmod(0o755)
            log = root / "downloads.log"
            cache = root / "cache"
            environment = os.environ.copy()
            environment.update({
                "PATH": str(root) + os.pathsep + environment["PATH"],
                "ROBOLECTRIC_CACHE_DIR": str(cache),
                "ROBOLECTRIC_ANDROID_ALL_VERSION": "test-v1",
                "ROBOLECTRIC_ANDROID_ALL_SHA256": hashlib.sha256(FAKE_JAR).hexdigest(),
                "FAKE_ARIA2_LOG": str(log),
                "FAKE_ARIA2_MODE": mode,
            })
            command = ["bash", str(FETCH_SCRIPT)]
            result = subprocess.run(
                command, cwd=ROOT, env=environment, capture_output=True,
                text=True, timeout=15, check=False,
            )
            urls = log.read_text().splitlines()
            artifact = cache / "android-all-instrumented-test-v1.jar"
            cached_bytes = artifact.read_bytes() if artifact.exists() else None
            if result.returncode == 0:
                repeat = subprocess.run(
                    command, cwd=ROOT, env=environment, capture_output=True,
                    text=True, timeout=15, check=False,
                )
                self.assertEqual(0, repeat.returncode)
                self.assertEqual(urls, log.read_text().splitlines())
            return result, urls, cached_bytes

    def test_primary_maven_central_endpoint(self):
        result, urls, cached = self.run_scenario("success")
        self.assertEqual(0, result.returncode)
        self.assertEqual(1, len(urls))
        self.assertIn("repo.maven.apache.org", urls[0])
        self.assertEqual(FAKE_JAR, cached)

    def test_fallback_on_primary_download_error(self):
        result, urls, cached = self.run_scenario("first-fail")
        self.assertEqual(0, result.returncode)
        self.assertEqual(2, len(urls))
        self.assertIn("repo1.maven.org", urls[1])
        self.assertEqual(FAKE_JAR, cached)

    def test_fallback_on_bad_checksum(self):
        result, urls, cached = self.run_scenario("first-invalid")
        self.assertEqual(0, result.returncode)
        self.assertEqual(2, len(urls))
        self.assertEqual(FAKE_JAR, cached)

    def test_google_mirror_when_both_central_endpoints_fail(self):
        result, urls, cached = self.run_scenario("central-fail")
        self.assertEqual(0, result.returncode)
        self.assertEqual(3, len(urls))
        self.assertIn("maven-central.storage-download.googleapis.com", urls[2])
        self.assertEqual(FAKE_JAR, cached)

    def test_all_endpoints_fail_closed(self):
        result, urls, cached = self.run_scenario("both-fail")
        self.assertNotEqual(0, result.returncode)
        self.assertEqual(3, len(urls))
        self.assertIsNone(cached)


if __name__ == "__main__":
    unittest.main()
