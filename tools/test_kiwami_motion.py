import unittest
from unittest.mock import patch
from kiwami_motion import capture, compare, summary


def sample(hz=60, kind="A", gap=33):
    return dict(kind=kind, hz=hz, rel=[-610, -590, -570, -570 + gap, 810])


class MotionTests(unittest.TestCase):
    def test_window_and_refresh_rate(self):
        self.assertEqual(summary([sample()])["intervals"], 3)
        self.assertEqual(summary([sample(gap=25)])["long_gaps"], 0)
        self.assertEqual(summary([sample(120)])["long_gaps"], 3)

    def test_summary(self):
        s = summary([sample(), sample(gap=100)])
        self.assertEqual(s["per_trial_ms"], [33, 100])
        self.assertEqual(s["long_gaps"], 2)
        self.assertEqual(s["p95_ms"], 100)

    def test_order_and_refresh_guard(self):
        for baseline in [[sample(90)], [sample(kind="B")], []]:
            with self.assertRaises(ValueError):
                compare([sample()], baseline)

    def test_incomplete_and_disordered(self):
        for rel in [[], [-500, 800], [-600, 700], [-700, 0, 0, 800]]:
            with self.assertRaises(ValueError):
                summary([dict(sample(), rel=rel)])

    def test_return_after_title_change_excluded_from_warm_group(self):
        records = [sample()] * 10 + [sample(kind="B"), sample(gap=133)]
        groups = compare(records, records)["A"]
        self.assertEqual(groups["eighth_to_tenth"]["candidate"]["peak_ms"], 33)
        self.assertEqual(groups["all"]["candidate"]["peak_ms"], 133)

    @patch("kiwami_motion.home_focused", return_value=False)
    @patch("kiwami_motion.shell", return_value="nox.kiwami/.MainActivity")
    def test_wrong_window_never_sends_input(self, shell, focus):
        with self.assertRaises(ValueError):
            capture("A", "input tap 1 2")
        shell.assert_called_once_with("dumpsys", "SurfaceFlinger", "--list")
