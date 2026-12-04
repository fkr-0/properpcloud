"""Keep the normative build-toolchain versions tied to committed Gradle inputs."""

from __future__ import annotations

import re
import tomllib
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def _mapping_block(lines: list[str], key: str, indent: int) -> list[str]:
    marker = f"{' ' * indent}{key}:"
    start = next(
        (index for index, line in enumerate(lines) if line == marker),
        None,
    )
    if start is None:
        raise AssertionError(f"missing YAML mapping {key!r} at indent {indent}")

    end = len(lines)
    for index in range(start + 1, len(lines)):
        line = lines[index]
        if line.strip() and not line.lstrip().startswith("#"):
            current_indent = len(line) - len(line.lstrip())
            if current_indent <= indent:
                end = index
                break
    return lines[start + 1 : end]


def _scalar(block: list[str], key: str, indent: int) -> str:
    pattern = re.compile(rf"^{' ' * indent}{re.escape(key)}:\s*([^\s#]+)\s*$")
    for line in block:
        match = pattern.fullmatch(line)
        if match:
            return match.group(1).strip("'\"")
    raise AssertionError(f"missing YAML scalar {key!r} at indent {indent}")


class ToolchainSpecTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.spec_lines = (ROOT / "spec/build.yml").read_text(encoding="utf-8").splitlines()

    def test_spec_gradle_version_matches_committed_wrapper(self) -> None:
        toolchain = _mapping_block(self.spec_lines, "toolchain", 2)
        gradle = _mapping_block(toolchain, "gradle", 4)
        documented_version = _scalar(gradle, "version", 6)

        wrapper = (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text(
            encoding="utf-8"
        )
        distribution_url = re.search(r"(?m)^distributionUrl=(.+)$", wrapper)
        self.assertIsNotNone(distribution_url, "Gradle wrapper distributionUrl is required")
        version_match = re.search(
            r"(?:^|/)gradle-([0-9][0-9A-Za-z.+-]*)-bin\.zip$",
            distribution_url.group(1),
        )
        self.assertIsNotNone(version_match, "wrapper must use a versioned Gradle bin distribution")
        self.assertRegex(
            wrapper,
            r"(?m)^distributionSha256Sum=[0-9a-f]{64}$",
            "Gradle distribution checksum must remain pinned",
        )
        self.assertEqual(documented_version, version_match.group(1))

    def test_spec_agp_version_matches_version_catalog_plugin(self) -> None:
        toolchain = _mapping_block(self.spec_lines, "toolchain", 2)
        plugins = _mapping_block(toolchain, "plugins", 4)
        documented_version = _scalar(plugins, "Android_Gradle_Plugin", 6)

        catalog = tomllib.loads(
            (ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8")
        )
        catalog_version = catalog["versions"]["agp"]
        self.assertEqual(
            catalog["plugins"]["android-application"]["version"]["ref"],
            "agp",
        )
        self.assertEqual(
            catalog["plugins"]["android-library"]["version"]["ref"],
            "agp",
        )
        self.assertEqual(documented_version, catalog_version)


if __name__ == "__main__":
    unittest.main()
