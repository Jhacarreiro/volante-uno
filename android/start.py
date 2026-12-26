"""Install or start Volante UNO on one explicitly selected Android TV."""
import argparse
import hashlib
from pathlib import Path
import re
import shlex
import shutil
import subprocess
import sys
import time

PACKAGE = "pt.volante.uno"
HELPER = PACKAGE + ".pad"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("device", help="ADB serial or TV address including its port")
    parser.add_argument("--install", action="store_true", help="Install or update the companion first")
    parser.add_argument("--apk", type=Path, default=Path(__file__).with_name("Volante-UNO.apk"))
    parser.add_argument("--stop", action="store_true", help="Stop the app and per-boot helper")
    parser.add_argument("--background", action="store_true", help="Leave the home screen unchanged")
    args = parser.parse_args()
    adb = shutil.which("adb")
    if not adb:
        sys.exit("Install Android SDK Platform Tools and add adb to PATH.")
    if not args.device or args.device.startswith("-"):
        sys.exit("Provide one ADB serial or host:port.")

    def run(*cmd, timeout=15):
        return subprocess.run([adb, *cmd], check=True, stdout=subprocess.PIPE,
                              text=True, timeout=timeout).stdout.strip()

    def tv(*cmd, timeout=15):
        return run("-s", args.device, *cmd, timeout=timeout)

    def shell(command):
        return tv("shell", command)

    if ":" in args.device:
        print(run("connect", args.device))
    if tv("get-state") != "device":
        sys.exit("Check the Android TV authorization prompt.")
    print("Selected", shell("getprop ro.product.model"))
    if "feature:android.software.leanback" not in shell("pm list features"):
        sys.exit("An Android TV device is required.")
    apk = args.apk
    expected = Path(str(apk) + ".sha256").read_text(encoding="ascii").split()[0].lower()
    if not re.fullmatch("[a-f0-9]{64}", expected) or hashlib.sha256(apk.read_bytes()).hexdigest() != expected:
        sys.exit("APK checksum mismatch.")
    if args.install and not args.stop:
        result = tv("install", "-r", str(apk), timeout=90)
        if "Success" not in result:
            sys.exit(result)
    path = shell("pm path " + PACKAGE).removeprefix("package:")
    if not re.fullmatch(r"/data/app/[\w./=+~-]+/base\.apk", path):
        sys.exit("No matching single APK. Use --install for a first install.")
    if shell("sha256sum " + shlex.quote(path)).split()[0] != expected:
        sys.exit("The installed build differs. Use its matching release bundle.")
    match = re.search(r"^package:pt\.volante\.uno\s+uid:(\d+)$",
                      shell("cmd package list packages -U " + PACKAGE), re.M)
    if not match:
        sys.exit("Could not verify the package UID.")
    uid = int(match[1])

    def helper():
        return shell("pidof " + HELPER + " || true")

    old = helper()
    if old and (args.install or args.stop):
        if not old.isdigit() or shell("cat /proc/" + old + "/cmdline | tr -d '\\000'") != HELPER:
            sys.exit("Unexpected helper identity. Restart the TV before continuing.")
        shell("kill -TERM " + old)
        time.sleep(0.6)
    if args.stop:
        shell("am force-stop " + PACKAGE)
        return
    if not helper():
        log = "/data/local/tmp/volante-uno.log"
        shell(f"CLASSPATH={shlex.quote(path)} nohup app_process /system/bin --nice-name={HELPER} "
              f"{PACKAGE}.Pad {uid} </dev/null >{log} 2>&1 &")
        time.sleep(1.7)
        if not helper() or "Ready for Volante UNO" not in shell("head -n 2 " + log):
            sys.exit("Helper did not start. Check the TV log at " + log)
    print("Wheel helper running")
    if not args.background:
        print(shell("am start -n " + PACKAGE + "/.Panel"))


if __name__ == "__main__":
    try:
        main()
    except (OSError, subprocess.SubprocessError) as error:
        sys.exit(str(error))
