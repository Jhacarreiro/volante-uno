# Volante UNO

Use an Arduino UNO as a steering wheel on Android TV or Windows. Turn a rotary encoder to steer, use two potentiometers as pedals, and add four buttons and a thumbstick. The UNO sends serial data over USB. The companion translates it into gamepad input.

**[Download the latest release](https://github.com/Jhacarreiro/volante-uno/releases/latest)** · [Português](docs/pt-PT.md) · [Wiring](docs/hardware.md) · [Build and test](CONTRIBUTING.md)

| Where you play | What you need | What the game sees |
|---|---|---|
| Android TV | FT232R serial interface, Android 8+ with USB host, ADB and access to UHID for the Android shell | Virtual gamepad with Xbox 360 controls |
| Windows 10/11 x64 | USB serial port, Python 3.10+ with Tk, pyserial and vJoy 2.2.2.0 | vJoy DirectInput controller |

The reference build uses an ATmega328P at 16 MHz, a 600-pulse encoder and a single FT232R interface. Android TV support was developed on a SHIELD TV running Android 11. The Android app currently supports USB ID `0403:6001` only. Check your board before building. Many UNO boards use another USB chip. Windows can use a manually selected serial port.

This is a gamepad adapter. There is no force feedback, motor control, physical centering or Xbox console support. Cloud clients and games may apply their own input filters. See [how to test your setup](docs/usage.md).

## First drive

1. **Wire and flash** the [UNO](docs/hardware.md). Reserve D0 and D1 for USB serial. Use D2 and D3 for the encoder. If you already run W9, keep your current firmware.
2. **Choose a companion.** Download and extract `Volante-UNO.zip` from Releases. Follow the [Android TV](docs/usage.md#android-tv) or [Windows](docs/usage.md#windows) steps.
3. **Calibrate.** Release both pedals and the stick. Start pedal calibration, press and release each pedal fully, then save. Check the two output percentages. Choose any wheel position as straight ahead and select Center.
4. **Drive.** Start the virtual controller before opening the game. Keep the companion running. On TV, press Home to switch apps.

## Steering feel

| Control | Choices | Default |
|---|---|---|
| Total rotation | 270° Arcade, 360° Default, 540° Pro/Drift | 360° |
| Reduce dead zone | Low (5%), Normal (10%), High (20%) | 10% |
| Steering type | Linear, Progressive Soft, Progressive Sport | Progressive Soft |

Fresh installs start in English. On Android TV, the language button shows the current language. Select it to choose English or Portuguese. Upgrades keep the selected language, rotation and pedal calibration. The previous reduction level follows its name, so Normal becomes 10%. Steering type replaces fine tuning and starts at Progressive Soft.

At 360°, turning 180° either way produces full steering. With 10% dead zone reduction, 90° sends 55% on Linear, about 47% on Progressive Soft and 38% on Progressive Sport. Both progressive profiles provide finer control near center and more response near the ends. The reduction ramps in over the first 3°. Lower it if steering jumps, raise it if the game ignores small movements.

Settings persist on each device. The encoder has no absolute center. Extra travel at full lock is discarded. Turn back one encoder tick and steering immediately starts returning to center. If you turn past the stop, the physical center mark shifts by that excess. Align your mark and press Center to reset it. A game with a different dead zone may need a different setting.

## What's included

- [Firmware](firmware/wheel.c) and [serial protocol](docs/hardware.md#serial-protocol)
- [Android TV app and local helper](android/) with English and Portuguese controls
- [Windows vJoy feeder](windows/Volante.pyw) with the same steering settings
- [Tests, release checks and build instructions](CONTRIBUTING.md)

I started with [Rahel’s 900 Degree Racing Wheel Controller](https://cults3d.com/en/3d-model/tool/900-degree-racing-wheel-controller) and adapted the electronics for an UNO. The code here stands on its own. The original mechanical designs, photos, tutorial, third-party firmware and installers are separate and are not distributed here.

[MIT license](LICENSE) for this project's code. Third-party tools and designs retain their own licenses. This is an independent DIY project.
