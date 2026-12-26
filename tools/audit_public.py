"""Check staged sources, Git history and optional release artifacts before sharing."""
import argparse
import io
from pathlib import Path
import re
import subprocess
import sys
import zipfile

RULES = {
    "private IP": r"(?<![\d.])(?:10\.\d{1,3}|192\.168|172\.(?:1[6-9]|2\d|3[01]))(?:\.\d{1,3}){2}(?![\d.])",
    "local path": r"(?i)(?:[a-z]:[\\/]+(?:users|documents and settings)[\\/]|/(?:home|Users|Volumes|data/workspace)/[a-z0-9._-]+)",
    "private host": r"(?i)\b[a-z0-9-]+\.(?:internal|lan|home\.arpa)(?![\w.-])",
    "credential": r"(?i)(?:gh[pousr]_[a-z0-9]{28,}|github_pat_[a-z0-9_]{40,}|-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----|https?://[^/\s:@]+:[^/\s@]+@|(?:password|token|secret|api_key)\s*[:=]\s*['\"]?[a-z0-9._-]{12,})",
}
FORBIDDEN = re.compile(r"(?i)(?:^|/)(?:\.env(?:\..*)?|\.claude|\.ssh|calibration\.json|[^/]+\.(?:p12|pass|pem|jks|keystore|bin|log|csv|bak))$")


def scan(label, data):
    text = data.decode("utf-8", "ignore")
    violations = [name for name, rule in RULES.items() if re.search(rule, text)]
    if FORBIDDEN.search(label):
        violations.append("private file type")
    if violations:
        raise ValueError(f"{label} flagged for " + ", ".join(violations))


def artifact(label, data):
    scan(label, label.encode())
    if label.endswith((".apk", ".zip")):
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            for name in archive.namelist():
                if name.startswith("/") or ".." in Path(name).parts:
                    raise ValueError("Unsafe member path")
                artifact(name, archive.read(name))
    else:
        scan(label, data)


def git(*args):
    return subprocess.check_output(["git", *args])


def self_test():
    for label, example in [
        ("config", ".".join(["192", "168", "77", "21"])),
        ("log", "/ho" + "me/example/sharing"),
        ("doc", "C:" + "/Users/" + "sample/test"),
        ("doc", "gh" + "p_" + "Z" * 36),
        ("config", "office" + ".lan"),
        ("private." + "keystore", "binary"),
    ]:
        try:
            scan(label, example.encode())
        except ValueError:
            continue
        raise AssertionError("Unsafe fixture accepted")
    scan("README.md", b"adb connect 192.0.2.1:5555")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--all", action="store_true", help="Include every reachable commit and tag")
    parser.add_argument("artifacts", nargs="*")
    args = parser.parse_args()
    self_test()
    seen = set()
    for entry in git("ls-files", "-s", "-z").split(b"\0"):
        if not entry:
            continue
        info, path = entry.split(b"\t", 1)
        mode, oid, stage = info.decode().split()
        if mode not in ("100644", "100755") or stage != "0":
            raise ValueError("Unsupported Git entry")
        name = path.decode()
        scan(name, path)
        data = git("cat-file", "blob", oid)
        if b"\0" in data:
            raise ValueError(f"Unexpected staged binary: {name}")
        scan(name, data)
        seen.add(oid)
    if args.all:
        scan("refs", git("for-each-ref", "--format=%(refname)"))
        for row in git("rev-list", "--objects", "--all").decode().splitlines():
            oid, _, path = row.partition(" ")
            scan(path, path.encode())
            if oid not in seen:
                kind = git("cat-file", "-t", oid).strip().decode()
                if kind in ("blob", "commit", "tag"):
                    scan(oid, git("cat-file", kind, oid))
                seen.add(oid)
    for name in args.artifacts:
        p = Path(name)
        artifact(p.name, p.read_bytes())
    print(f"Public audit passed: {len(seen)} Git objects and {len(args.artifacts)} artifacts")


if __name__ == "__main__":
    try:
        main()
    except ValueError as error:
        sys.exit(str(error))
