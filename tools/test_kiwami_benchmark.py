import unittest
from unittest.mock import patch
from kiwami_benchmark import frame_metrics, home_focused, regressions, sample


class BenchmarkTests(unittest.TestCase):
    @patch('kiwami_benchmark.shell')
    def test_focus(self, shell):
        for pkg, component in [('nox.kiwami', '.MainActivity'),
                               ('nox.kiwami.beta', 'nox.kiwami.MainActivity')]:
            shell.return_value = f'mCurrentFocus=Window{{123 u0 {pkg}/{component}}}'
            self.assertTrue(home_focused(pkg))
        shell.assert_called_with('dumpsys', 'window')
        self.assertFalse(home_focused('nox.kiwami'))
        shell.return_value = 'mCurrentFocus=null\nmFocusedApp=nox.kiwami/.MainActivity'
        self.assertFalse(home_focused('nox.kiwami'))
        shell.return_value = 'mCurrentFocus=Window{123 u0 nox.kiwami/.MainActivityOverlay}'
        self.assertFalse(home_focused('nox.kiwami'))

    def test_sparse_runs_keep_launch_comparison(self):
        before = dict(sampled_frames=24, median_launch_ms=100, p95_frame_ms=20)
        after = dict(sampled_frames=200, median_launch_ms=120, p95_frame_ms=40)
        self.assertEqual(regressions(after, before, 10), ['median_launch_ms'])

    def test_frame_budget(self):
        frames = dict(enumerate([8, 10, 15, 20]))
        for hz, expected in [(60, 25), (90, 50), (120, 75)]:
            self.assertEqual(frame_metrics(frames, hz)['percent_over_budget'], expected)

    def test_percentile(self):
        metrics = frame_metrics(dict(enumerate(range(1, 101))), 60)
        self.assertEqual(metrics['p95_frame_ms'], 95)
        self.assertEqual(metrics['median_frame_ms'], 50.5)

    def test_empty(self):
        with self.assertRaises(ValueError):
            frame_metrics({}, 60)

    @patch('kiwami_benchmark.shell')
    def test_frame_filter(self, shell):
        shell.return_value = """---PROFILEDATA---
Flags,IntendedVsync,FrameCompleted,
0,100,8000100,
1,200,300,
0,400,300,
---PROFILEDATA---"""
        self.assertEqual(sample('test'), {100: 8})

    def test_regression(self):
        before = dict(median_launch_ms=100, p95_frame_ms=20, pss_after_MiB=300)
        after = dict(median_launch_ms=110, p95_frame_ms=23, pss_after_MiB=None)
        self.assertEqual(regressions(after, before, 10), ['p95_frame_ms'])
