# Wiring and firmware

Use a **16 MHz ATmega328P** with an Arduino-compatible serial bootloader. Android TV also needs an FT232R (`0403:6001`). On Windows, check Device Manager → device properties → Details → Hardware IDs. The USB interface identifies the converter, not the AVR.

Disconnect power before rewiring. Use 5 V compatible signal levels and a shared ground. Check the datasheet for your encoder, as wire colors, supply voltage and output circuits vary.

| Input | UNO connection |
|---|---|
| Quadrature A / B | D2 / D3, 600 pulses per revolution per channel |
| Accelerator / brake | Potentiometer wipers to A0 / A1, outer ends to 5 V and GND |
| Thumbstick X / Y | A2 / A3, supply the module from 5 V and GND |
| Button common | D5, driven low by this firmware |
| A / B / X / Y | Normally open switches from D13 / D11 / D12 / D4 to D5 |
| D0 and D1 | Leave both free for USB serial |

The main MCU ICSP header signals SCK, MOSI and MISO correspond to D13, D11 and D12. Use digital pins if in doubt. Keep the buttons released while flashing. For a compatible open-collector encoder, use a separate pull-up for each output. This example uses 4.7 kΩ.

```text
5 V ── 4.7 kΩ ──┬── D2
                └── encoder A
5 V ── 4.7 kΩ ──┬── D3
                └── encoder B
GND ─────────────── encoder GND
```

A and B must stay separate. If the error counter increases while the wheel angle stays at zero, check for a solder bridge or shared signal wire. The counter wraps at 256. Reverse steering in the app if needed.

## Flash the UNO

Download the firmware from the [release bundle](https://github.com/Jhacarreiro/volante-uno/releases/latest) or compile it with `make -C firmware` using AVR GCC, avr-libc and AVR binutils. Close all programs using the serial port. Replace `PORT` in the following commands with your serial port. Use [AVRDUDE](https://github.com/avrdudes/avrdude/releases) with its matching configuration file.

```sh
avrdude -p m328p -c arduino -P PORT -b 115200 -n -v
avrdude -p m328p -c arduino -P PORT -b 115200 -n -A -U flash:r:before.bin:r -U flash:v:before.bin:r
```

Check for signature `1E 95 0F` and a successful backup verification. Use a fresh backup filename each time. This saves flash only. A complete flash backup can include the bootloader, so keep it private and use an application-only image for a normal serial restore. Stop if the board or bootloader differs.

The next command replaces the program. It uses the bootloader and verifies the new firmware.

```sh
avrdude -p m328p -c arduino -P PORT -b 115200 -D -U flash:w:wheel.hex:i
```

If already running the streaming firmware, use the board reset button just as the uploader connects if automatic reset fails. Do not force a signature mismatch. Use a USB data cable.

## Serial protocol

115200 baud, 8N1, 100 frames per second. Each 20-byte W9 frame uses little-endian fields.

| Offset | Data |
|---|---|
| 0–1 | ASCII W9 |
| 2 | Sequence, modulo 256 |
| 3 | Button mask, bits 0–3 for A, B, X, Y |
| 4–7 | Encoder count, interpreted as signed with modular subtraction |
| 8–15 | Four unsigned 16-bit ADC readings in A0–A3 order, each 0–1023 |
| 16 | Invalid quadrature transitions, modulo 256 |
| 17 | Reserved, zero |
| 18–19 | CRC-16/Modbus over bytes 0–17, initial value 0xFFFF |

A 600 PPR encoder produces 2400 counts per revolution at 4× decoding. For a different PPR, adjust the companion's `Steering.PPR` or Windows `ppr` and rebuild or restart it. All steering tuning is done in the companion.
