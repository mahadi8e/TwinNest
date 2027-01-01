"""Compare vendored engine with the pinned upstream Git tree and check privacy guards."""
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
REV = "89b59836c66f173756a4ae258cf379a957649820"
MODULES = ["Bcore", "black-reflection", "compiler"]
EXCEPTIONS = {
    "Bcore/src/main/AndroidManifest.xml",
    "Bcore/src/main/java/top/niunaijun/blackbox/app/configuration/ClientConfiguration.java",
    "Bcore/src/main/java/top/niunaijun/blackbox/utils/LogSender.java",
}

def git(path, *args):
    return subprocess.check_output(["git", "-C", str(path), *args], text=True)

def source_hashes(path):
    return {name: git(path, "hash-object", name).strip()
            for name in git(path, "ls-files", *MODULES).splitlines()}

if __name__ == "__main__":
    import sys
    upstream = Path(sys.argv[1]).resolve()
    assert git(upstream, "rev-parse", "HEAD").strip() == REV
    expected, actual = source_hashes(upstream), source_hashes(ROOT)
    assert expected.keys() == actual.keys(), (expected.keys() - actual.keys(), actual.keys() - expected.keys())
    diff = {name for name in expected if expected[name] != actual[name]}
    assert diff == EXCEPTIONS, diff
    config = (ROOT / next(x for x in EXCEPTIONS if x.endswith("ClientConfiguration.java"))).read_text()
    sender = (ROOT / next(x for x in EXCEPTIONS if x.endswith("LogSender.java"))).read_text()
    assert "return null;" in config.split("getLogSenderChatId()", 1)[1]
    assert "External log uploads are disabled" in sender
    assert "http" not in sender and "URLConnection" not in sender
    print(f"PASS: {len(actual) - len(diff)} byte-identical engine files; {len(diff)} documented exceptions")
