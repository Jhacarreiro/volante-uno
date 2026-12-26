# Setup and troubleshooting

Download **Volante-UNO.zip** from [Releases](https://github.com/Jhacarreiro/volante-uno/releases/latest). Verify its SHA-256 against the published checksums before running any tool. Extract it and run the commands below from the extracted directory. The Android and Windows paths are independent.

## Android TV

1. Install [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools) and Python 3.10 or later on a computer. Make sure `adb` is on PATH. The launcher uses the standard Python library.
2. Enable debugging on the TV on a trusted network. Authorize only your own computer. If the TV requires pairing, use the TV's pairing prompt and `adb pair` first. Use the connection address, not the pairing port.
3. Replace `TV_ADDRESS:PORT` with the address shown on your TV, or pass a USB serial from `adb devices`. Keep the APK and its checksum next to the script. On Windows, use `py -3` if `python3` is unavailable.

```sh
python3 start.py TV_ADDRESS:PORT --install
```

4. Connect the flashed UNO to the TV by USB. Select **Connect controller** and allow access. Release pedals and stick, choose **Calibrate pedals**, then fully press and release each pedal separately. Select **Save pedals** and **Center**. The calibrated gamepad starts automatically.
5. Wait for the active message. Press Home and open your game or streaming client. The wheel maps to left stick X, brake to LT and throttle to RT. The stick button switches between right analog and D-pad controls. The original left input now means up, up means right, right means down and down means left. A+B invokes Menu, X+Y invokes View. Hold both buttons together.

The helper runs locally with the Android shell identity and uses `/dev/uhid`. It reads only fixed-size controller input from the app's read-only provider. The APK requests no Internet permission. For safety, only use a build you trust. Use **Disconnect controller** to release the controller and USB. Android TV firmware may restrict UHID access or stop background helpers. If the helper is unavailable, check debugging authorization and the helper log. Do not disable Android's security protections.

After a TV reboot run the first command below. The second stops the app and helper. Disconnect ADB and turn off network debugging when finished. If this also stops the helper on your TV, start it again before playing.

```sh
python3 start.py TV_ADDRESS:PORT
python3 start.py TV_ADDRESS:PORT --stop
```

Use the same signing identity for updates. Locally built APKs may use a different key from the release. Uninstalling the old app clears its saved settings. The public release does not need a private server.

## Windows

1. Install [vJoy 2.2.2.0 from Brunner](https://github.com/BrunnerInnovation/vJoy/releases/tag/v2.2.2.0). Enable device 1 with axes X, Y, Z, Rx, Ry and at least four buttons.
2. Install a 64-bit Python 3.10+ with Tk, then run the following in the extracted folder.

```powershell
py -3 -m pip install -r requirements.txt
py -3 Volante.pyw
```

3. Select only your UNO's COM port. Opening a port may reset the board. Click **Connect**. Select **Set rest**, fully press and release each pedal, then choose **Save pedals** and start vJoy. Leave the window open. Check the output with `joy.cpl`.
4. Bind X to steering, Y to throttle, Z to brake, Rx and Ry to the stick. The four physical buttons map directly to buttons 1–4. Games that only accept XInput may not support vJoy.

Windows saves settings in `%LOCALAPPDATA%/VolanteUNO/calibration.json`. To force Portuguese or English, set `VOLANTE_LANG` to `pt` or `en` before starting the program.

## Test input before playing

- The wheel should read zero at center and increase to the right. Existing direction preferences are retained. For new builds swap encoder A and B with power disconnected if needed. The displayed angle is physical rotation. The percentage on TV or bar on Windows represents output after tuning.
- Set steering compensation to 0% when testing a game with its own dead zone at zero. Switch to Medium or High only if you still have to turn too far. Reduce it if the car lurches when leaving center.
- Check that released pedals read 0% and fully pressed pedals reach 100%. The app captures each peak independently and uses the middle 88% of travel. A moving rest point can cause unwanted input. Check the linkage and repeat calibration if needed.
- If the stream stops, check the board type, USB cable, W9 firmware and port selection. Only one application may own the serial connection at a time.
