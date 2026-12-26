# Build and verify

Use a clean checkout. Set up the pre-push check with `git config core.hooksPath .githooks`. Use Python 3.10+, Git and JDK 17 for portable checks.

```sh
python3 tools/audit_public.py --all
python3 -m unittest discover -s tests -v
mkdir -p build/check
javac -encoding UTF-8 -d build/check android/Core.java android/Steering.java android/check/Checks.java
java -ea -cp build/check pt.volante.uno.Checks
```

The tests use synthetic encoder and pedal values, valid and damaged serial frames and a sweep over all rotation and sensitivity choices. Verify live USB behavior separately.

## Firmware and Windows

Run `make -C firmware` with Make, gcc-avr, avr-libc and AVR binutils. The resulting `firmware/wheel.hex` targets a 16 MHz ATmega328P. For Windows run the feeder directly from the `windows` folder. See [setup](docs/usage.md).

## Android TV

On Linux or macOS with JDK 17, Python 3 and the Android SDK, set `ANDROID_HOME` to your SDK. Install Android platform 36 and build-tools 36.0.0. Run `sh android/build.sh`. The output is `android/out/Volante-UNO.apk` and its SHA-256 file. A local signing identity is generated once under `android/out`. Back it up privately if you intend to upgrade that build. For an existing single-key keystore, set `WHEEL_KEYSTORE` and `WHEEL_PASSWORD_FILE` to absolute file paths. Keep the key and password outside Git.

Run `python3 android/start.py TV_ADDRESS:PORT --apk android/out/Volante-UNO.apk --install` with a trusted TV. Test that calibration survives a restart and that a USB disconnect releases the gamepad.

## Release checklist

- [ ] Review all changed paths, commit messages, reachable branches and tags. Exclude credentials, device IDs, backups, logs, local configuration and third-party assets.
- [ ] Run the portable checks above and build from the exact release commit. Verify the APK signing certificate and firmware target.
- [ ] Include the APK with its checksum, launcher, Windows feeder and requirements, firmware HEX, license and guides in the release ZIP.
- [ ] Run `python3 tools/audit_public.py --all dist/*.zip` with the final artifacts. Inspect compressed members, release notes and checksums before publishing.
- [ ] Verify the anonymous download, hashes and the documented installation path. State any missing hardware tests.
