import json
import subprocess
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "scripts" / "ci-dependency-preflight.sh"
MISSING_PLUGIN = (
    "Plugin [id: 'org.jetbrains.kotlin.jvm', version: '2.4.21', apply: false] "
    "was not found in any of the following sources:"
)
DRIVER = textwrap.dedent(
    """\
    import json
    import pathlib
    import sys

    receipt = pathlib.Path(sys.argv[1])
    attempts = json.loads(receipt.read_text()) if receipt.exists() else []
    attempts.append(sys.argv[4:])
    receipt.write_text(json.dumps(attempts))
    print(sys.argv[2], flush=True)
    raise SystemExit(17 if len(attempts) <= int(sys.argv[3]) else 0)
    """
)


class DependencyPreflightTest(unittest.TestCase):
    def run_scenario(self, message, fail_until):
        with tempfile.TemporaryDirectory() as directory:
            receipt = Path(directory) / "attempts.json"
            result = subprocess.run(
                ["bash", str(SCRIPT), sys.executable, "-c", DRIVER,
                 str(receipt), message, str(fail_until)],
                cwd=ROOT, capture_output=True, text=True, timeout=15, check=False,
            )
            return result, json.loads(receipt.read_text())

    def test_success_only_configures(self):
        result, attempts = self.run_scenario("BUILD SUCCESSFUL", 0)
        self.assertEqual(0, result.returncode)
        self.assertEqual([["--no-configuration-cache", "help"]], attempts)

    def test_actual_ci_missing_plugin_error_recovers_once(self):
        result, attempts = self.run_scenario(MISSING_PLUGIN, 1)
        self.assertEqual(0, result.returncode)
        self.assertEqual([
            ["--no-configuration-cache", "help"],
            ["--no-configuration-cache", "--refresh-dependencies", "--info", "help"],
        ], attempts)
        self.assertIn("refreshing metadata once", result.stderr)

    def test_persistent_missing_plugin_keeps_failure(self):
        result, attempts = self.run_scenario(MISSING_PLUGIN, 9)
        self.assertEqual(17, result.returncode)
        self.assertEqual(2, len(attempts))

    def test_unrelated_plugin_failure_not_retried(self):
        result, attempts = self.run_scenario(
            MISSING_PLUGIN.replace("org.jetbrains.kotlin.jvm", "example.invalid"), 9,
        )
        self.assertEqual(17, result.returncode)
        self.assertEqual(1, len(attempts))

    def test_signing_and_configuration_failures_not_retried(self):
        for message in (
            "Release signing is required but missing: keyAlias",
            "Script compilation error",
            "Assertion failed",
        ):
            with self.subTest(message=message):
                result, attempts = self.run_scenario(message, 9)
                self.assertEqual(17, result.returncode)
                self.assertEqual(1, len(attempts))

    def test_transient_http_errors_retry_once(self):
        for status in (429, 502, 503, 504):
            with self.subTest(status=status):
                result, attempts = self.run_scenario(
                    f"Received status code {status} from server", 1,
                )
                self.assertEqual(0, result.returncode)
                self.assertEqual(2, len(attempts))

    def test_missing_artifact_http_404_is_not_transient(self):
        result, attempts = self.run_scenario("Received status code 404 from server", 9)
        self.assertEqual(17, result.returncode)
        self.assertEqual(1, len(attempts))


class DependencyCacheContractTest(unittest.TestCase):
    def test_workflows_cache_only_dependencies_with_exact_input_identity(self):
        for name in ("android", "linux", "release"):
            with self.subTest(workflow=name):
                workflow = (ROOT / ".github/workflows" / f"{name}.yml").read_text()
                cache = workflow.split("- name: Cache Gradle data", 1)[1].split(
                    "\n      - name:", 1
                )[0]
                self.assertIn(".cache/gradle/caches/modules-2", cache)
                self.assertIn(".cache/gradle/wrapper/dists", cache)
                self.assertNotIn("restore-keys", cache)
                self.assertNotRegex(cache, r"(?m)^\s*(?:path: |)\.cache/gradle\s*$")
                for path in ("Dockerfile", "gradle.properties", "gradle/wrapper/*",
                             "gradle/libs.versions.toml", "**/*.gradle.kts"):
                    self.assertIn(f"'{path}'", cache)
                self.assertIn("-deps-v2-", cache)

    def test_ci_and_signing_disable_configuration_cache(self):
        makefile = (ROOT / "Makefile").read_text()
        ci = makefile.split("\nci:", 1)[1].split("\nshell:", 1)[0]
        self.assertIn("ci-dependency-preflight", ci)
        self.assertIn("--no-configuration-cache", ci)
        workflow = (ROOT / ".github/workflows/release.yml").read_text()
        self.assertIn("--no-configuration-cache --no-build-cache :app:assembleRelease", workflow)
        linux = (ROOT / ".github/workflows/linux.yml").read_text()
        self.assertLess(linux.index("run: make ci-dependency-preflight"),
                        linux.index("run: make linux-ci"))

    def test_ci_maven_mirror_is_forwarded_to_both_gradle_resolution_scopes(self):
        settings = (ROOT / "settings.gradle.kts").read_text()
        scopes = settings.split("repositoriesMode.set", 1)
        for scope in scopes:
            self.assertIn('providers.environmentVariable("PROPERPCLOUD_MAVEN_MIRROR").orNull == "google"', scope)
            self.assertLess(scope.index("https://maven-central.storage-download.googleapis.com/maven2"),
                            scope.index("mavenCentral()"))
        launcher = (ROOT / "scripts/docker-run.sh").read_text()
        self.assertIn('--env PROPERPCLOUD_MAVEN_MIRROR=', launcher)
        for name in ("android", "linux", "release"):
            workflow = (ROOT / ".github/workflows" / f"{name}.yml").read_text()
            self.assertIn("env:\n  PROPERPCLOUD_MAVEN_MIRROR: google\n", workflow.split("jobs:", 1)[0])

    def test_google_is_nonexclusive_and_filtered_in_both_resolution_scopes(self):
        settings = (ROOT / "settings.gradle.kts").read_text()
        self.assertEqual(2, settings.count("google {"))
        self.assertEqual(2, settings.count("content {"))
        self.assertEqual(2, settings.count("mavenCentral()"))
        self.assertNotIn("exclusiveContent", settings)
        self.assertNotIn("google()", settings)


if __name__ == "__main__":
    unittest.main()
