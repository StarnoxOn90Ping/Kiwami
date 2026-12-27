import unittest

from kiwami_panel import metrics, timestamps


class PanelTests(unittest.TestCase):
    def test_pending_and_duplicate_presentations(self):
        raw = "16666667\n0 14 0\n0 0 0\n0 14 0\n0 9223372036854775807 0\n0 12 0"
        self.assertEqual(timestamps(raw), [12, 14])

    def test_window_and_threshold(self):
        result = metrics([n * 1_000_000 for n in (1, 26, 56, 600)], 60)
        self.assertEqual(result, dict(intervals=2, over_budget=1, p95_ms=30, max_ms=30, span_ms=55))
        self.assertEqual(metrics([1, 16000001], 120)["over_budget"], 1)

    def test_sparse(self):
        for times in ([], [1], [1, 900000001]):
            with self.assertRaises(ValueError):
                metrics(times, 60)
