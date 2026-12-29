"""Verify playtime presentation is a cloud-only resource and consumes its values.

The formatter is executed on the JVM against a small resource/context fixture.
This verifies its arithmetic, resource IDs, and forwarding of actual translated
values, not Android's resource loader or a device's usage statistics.
"""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[3]
HOST = ROOT / "app/src/main"
CLOUD = ROOT / "cloud-ui/src/main"
LOCATIONS = {
    "values": "en", "values-ar": "ar", "values-es": "es",
    "values-hi": "hi", "values-in": "id", "values-pt": "pt",
    "values-th": "th", "values-tr": "tr", "values-vi": "vi",
    "values-zh-rCN": "zh-CN",
}


def cloud_strings():
    result = {}
    for directory, tag in LOCATIONS.items():
        root = ET.parse(CLOUD / "cloudResources/res" / directory / "playtime_strings.xml")
        values = {item.attrib["name"]: item.text for item in root.getroot()}
        result[tag] = (values["hm_playtime_hm"], values["hm_playtime_m"])
    return result


def java_string(value):
    # Resource XML is encoded as UTF-8; javac accepts the same encoding.
    return '"' + value.replace('\\', '\\\\').replace('"', '\\"').replace('\n', '\\n') + '"'


class CloudPlaytimeTest(unittest.TestCase):
    def test_cloud_only_resources_have_correct_format_arguments(self):
        for tag, (hours, minutes) in cloud_strings().items():
            with self.subTest(locale=tag):
                self.assertIn("%1$d", hours)
                self.assertIn("%2$d", hours)
                self.assertIn("%1$d", minutes)
                self.assertNotIn("%2$d", minutes)
        for root in (HOST / "java", HOST / "res"):
            for path in root.rglob("*"):
                if path.is_file() and path.suffix in {".kt", ".java", ".xml"}:
                    self.assertNotIn("hm_playtime_", path.read_text(encoding="utf-8"), str(path))

    @unittest.skipUnless(shutil.which("java"), "Java not installed")
    def test_formatter_reads_translations_and_formats_real_duration(self):
        compiler = ["javac"] if shutil.which("javac") else [
            "java", "-m", "jdk.compiler/com.sun.tools.javac.Main"
        ]
        if subprocess.run([*compiler, "-version"], capture_output=True).returncode:
            self.skipTest("Java compiler module not installed")
        with tempfile.TemporaryDirectory() as directory:
            work = Path(directory)
            fixtures = {
                "android/content/Context.java": """package android.content;
public abstract class Context {
    public abstract String getString(int id, Object... arguments);
}
""",
                "com/example/guarly/cloud/resources/R.java": """package com.example.guarly.cloud.resources;
public final class R {
    public static final class string {
        public static final int hm_playtime_hm = 1, hm_playtime_m = 2;
    }
}
""",
            }
            rows = ",\n".join("{" + ", ".join(java_string(x) for x in (tag, *values)) + "}"
                              for tag, values in cloud_strings().items())
            fixtures["PlaytimeHarness.java"] = """import java.util.Locale;
import android.content.Context;
import com.example.data.games.CloudPlaytimeFormatter;
import com.example.guarly.cloud.resources.R;
public final class PlaytimeHarness {
    static final String[][] VALUES = {
""" + rows + """
    };
    public static void main(String[] args) {
        for (String[] row : VALUES) {
            Locale locale = Locale.forLanguageTag(row[0]);
            Context context = new Context() {
                public String getString(int id, Object... arguments) {
                    if (id == R.string.hm_playtime_hm) {
                        if (arguments.length != 2) throw new AssertionError("hour arguments");
                        return String.format(locale, row[1], arguments);
                    }
                    if (id == R.string.hm_playtime_m) {
                        if (arguments.length != 1) throw new AssertionError("minute arguments");
                        return String.format(locale, row[2], arguments);
                    }
                    throw new AssertionError("unexpected resource " + id);
                }
            };
            long[][] samples = {{0,0,0}, {1,0,1}, {59,0,59}, {60,1,0},
                                {61,1,1}, {125,2,5}, {1440,24,0}, {1501,25,1}};
            for (long[] value : samples) {
                String got = CloudPlaytimeFormatter.format(context, value[0]);
                String expected = value[1] == 0
                    ? String.format(locale, row[2], value[2])
                    : String.format(locale, row[1], value[1], value[2]);
                if (!expected.equals(got)) throw new AssertionError(row[0] + ": " + got + " != " + expected);
            }
        }
        // New resource value on an alternate cloud generation is consumed;
        // neither source nor Android host has the resulting label hardcoded.
        Context updated = new Context() {
            public String getString(int id, Object... args) {
                if (id != R.string.hm_playtime_m) throw new AssertionError("expected minutes resource");
                return "updated: " + args[0];
            }
        };
        if (!"updated: 7".equals(CloudPlaytimeFormatter.format(updated, 7)))
            throw new AssertionError("changed value not consumed");
    }
}
"""
            sources = []
            for name, content in fixtures.items():
                path = work / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(content, encoding="utf-8")
                sources.append(str(path))
            formatter = CLOUD / "java/com/example/data/games/CloudPlaytimeFormatter.java"
            subprocess.run([*compiler, "-encoding", "UTF-8", "-d", str(work),
                            *sources, str(formatter)], check=True)
            subprocess.run(["java", "-cp", str(work), "PlaytimeHarness"], check=True)


if __name__ == "__main__":
    unittest.main()
