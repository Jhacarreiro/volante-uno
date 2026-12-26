import runpy
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
w = runpy.run_path(str(ROOT / "windows" / "Volante.pyw"))
profile = w["DEFAULT"]
steer = w["steering"]


class WheelTests(unittest.TestCase):
    def test_deadzone_and_center(self):
        self.assertEqual(steer(0, profile), 0)
        self.assertTrue(0 < steer(.15, profile) < .02)
        self.assertTrue(steer(3, profile) > .20)
        self.assertAlmostEqual(steer(90, profile), .60)
        self.assertLess(steer(90, dict(profile, curve=-2)), .60)
        self.assertGreater(steer(90, dict(profile, curve=2)), .60)
        self.assertAlmostEqual(steer(90, dict(profile, rotation=900, compensation=0)), .20)

    def test_reversal_wrap_and_saturation(self):
        for rotation in (180, 270, 360, 540, 900):
            for curve in range(-2, 3):
                cfg = dict(profile, rotation=rotation, curve=curve)
                limit = rotation / 2
                self.assertEqual(steer(limit, cfg), 1)
                self.assertEqual(steer(-limit-40, cfg), -1)
                self.assertLess(steer(limit-1, cfg), 1)
                for angle in (.15, 3, 5, 68):
                    self.assertAlmostEqual(steer(-angle, cfg), -steer(angle, cfg))
        self.assertAlmostEqual(w["angle"](-2147483648, 2147483647, profile), .15)
        self.assertAlmostEqual(w["angle"](100, 90, dict(profile, reverse=True)), -1.5)

    def test_partial_frames_corruption_and_reversed_pedal(self):
        data = bytes.fromhex("57390204dc05000020039001fe01fd01000003e2")
        buf = bytearray(b"noise" + data[:-1] + b"\0" + data[:7])
        self.assertEqual(list(w["decode"](buf)), [])
        buf.extend(data[7:])
        sample, = w["decode"](buf)
        cfg = dict(profile, rest=[200, 680], down=[800, 120], joy=[510, 509])
        for curve in (-2, 0, 2):
            values = w["convert"](sample, sample[0], dict(cfg, curve=curve))
            self.assertEqual(values[0], 0)
            self.assertAlmostEqual(values[1], 1)
            self.assertAlmostEqual(values[2], .5)
            self.assertEqual(values[3:], (0, 0, 4))


if __name__ == "__main__":
    unittest.main()
