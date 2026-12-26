"""Run with Python 3 and adb on PATH. Set Home as startup tab and unlock the phone first.
This force-stops Kiwami five times. Finish playback and downloads before testing.
Use the same device, refresh rate, cached library and release build type for each comparison.
"""
from pathlib import Path
import argparse, re, statistics, subprocess, time, json

def shell(*args):
    return subprocess.check_output(['adb', 'shell', *map(str,args)],text=True,timeout=60).replace('\r','')

def home_focused(pkg):
    component = re.escape(pkg) + r'/(?:nox\.kiwami)?\.MainActivity(?=[\s}])'
    return any(re.search(r'\bmCurrentFocus=Window\{[^}\n]*\s' + component, line)
               for line in shell('dumpsys', 'window').splitlines())

def sparse_frames(metrics):
    return metrics.get('sampled_frames', 60) < 60

def sample(pkg):
    frames={}
    for part in shell('dumpsys','gfxinfo',pkg,'framestats').split('---PROFILEDATA---'):
        keys=[]
        for line in part.strip().splitlines():
            fields=line.strip().split(',')
            if fields[0]=='Flags':
                keys=fields
            elif fields[0]=='0' and keys:
                row=dict(zip(keys,fields))
                start=int(row['IntendedVsync'])
                end=int(row['FrameCompleted'])
                if 0 < end-start < 10**10:
                    frames[start]=(end-start)/1e6
    return frames

def memory(pkg):
    data=shell('dumpsys','meminfo',pkg)
    value=re.search(r'TOTAL PSS:\s*(\d+)',data) or re.search(r'^\s*TOTAL\s+(\d+)',data,re.M)
    return round(int(value[1])/1024,1) if value else None

def frame_metrics(frames, hz):
    values = sorted(frames.values())
    if not values:
        raise ValueError('No frame timings available')
    budget = 1000 / hz
    return dict(
        target_hz=hz,
        frame_budget_ms=round(budget, 3),
        sampled_frames=len(values),
        median_frame_ms=round(statistics.median(values), 2),
        p95_frame_ms=round(values[(95 * len(values) - 1) // 100], 2),
        percent_over_budget=round(100 * sum(v > budget for v in values) / len(values), 1),
    )

def regressions(metrics, baseline, limit):
    keys = ('median_launch_ms', 'p95_frame_ms', 'pss_after_MiB')
    if sparse_frames(metrics) or sparse_frames(baseline):
        keys = ('median_launch_ms', 'pss_after_MiB')
    return [k for k in keys if metrics.get(k) is not None and baseline.get(k)
            and metrics[k] > baseline[k] * (1 + limit / 100)]

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--package',choices=['nox.kiwami','nox.kiwami.beta'],default='nox.kiwami')
    parser.add_argument('--output',type=Path,help='Save metrics as JSON')
    parser.add_argument('--baseline',type=Path,help='Compare against a saved run on this phone')
    parser.add_argument('--hz', type=int, default=60, help='Target frames per second')
    parser.add_argument('--fail-over', type=float, help='Allowed percentage increase in startup, p95 frame time or final PSS')
    args=parser.parse_args()
    if not 1 <= args.hz <= 500:
        parser.error('Choose a frame rate between 1 and 500')
    if args.fail_over is not None and (not args.baseline or not 0 <= args.fail_over < float('inf')):
        parser.error('--fail-over requires a baseline and a nonnegative finite limit')
    pkg=args.package
    baseline=json.loads(args.baseline.read_text()) if args.baseline else None
    device=shell('getprop','ro.product.model').strip()
    if baseline and (device,pkg)!=(baseline['device'],baseline['package']):
        raise SystemExit('Use the same phone model and app package for comparison')
    if baseline and baseline.get('target_hz',60) != args.hz:
        raise SystemExit('Use the same target frame rate for comparison')
    component=pkg+'/nox.kiwami.MainActivity'
    width,height=map(int,re.findall(r'(\d+)x(\d+)',shell('wm','size'))[-1])
    if width>=height: raise SystemExit('Use portrait mode')
    startup=[]
    for _ in range(5):
        result=shell('am','start','-S','-W','-n',component)
        timing=re.search(r'TotalTime:\s*(\d+)',result)
        if not timing or 'Status: ok' not in result: raise SystemExit(result)
        startup.append(int(timing[1]))
        time.sleep(5)
    input('Check that Home is visible and loaded. Press Enter to scroll automatically.')
    before=memory(pkg)
    frames={}
    for direction in [1,1,1,-1,-1,-1]*2:
        if not home_focused(pkg):
            raise SystemExit('Cannot confirm Kiwami is in front. Stopped before swipe.')
        shell('dumpsys','gfxinfo',pkg,'reset')
        y=int(height*.19)*direction
        shell('input','swipe',width//2,height//2+y,width//2,height//2-y,480)
        time.sleep(.55)
        frames.update(sample(pkg))
    if not frames: raise SystemExit('No frame timings available')
    metrics=dict(device=device,package=pkg,
        launch_ms=startup,median_launch_ms=statistics.median(startup),
        **frame_metrics(frames,args.hz),
        pss_before_MiB=before,pss_after_MiB=memory(pkg))
    sparse = sparse_frames(metrics) or bool(baseline and sparse_frames(baseline))
    if sparse:
        metrics['frame_warning'] = 'Fewer than 60 frames in a run. Use display timestamps for scrolling comparisons.'
    if baseline:
        if 'percent_over_budget' not in baseline and args.hz == 60:
            baseline['percent_over_budget']=baseline.get('percent_over_16_67ms')
        keys=('median_launch_ms','median_frame_ms','p95_frame_ms','percent_over_budget','pss_before_MiB','pss_after_MiB')
        metrics['change_from_baseline']={k:round(metrics[k]-baseline[k],2) for k in keys
                                         if metrics[k] is not None and baseline.get(k) is not None}
        if sparse:
            for key in ('median_frame_ms', 'p95_frame_ms', 'percent_over_budget'):
                metrics['change_from_baseline'].pop(key, None)
    result=json.dumps(metrics,indent=2)
    if args.output:
        args.output.write_text(result+'\n')
    print(result)
    if args.fail_over is not None:
        failed=regressions(metrics,baseline,args.fail_over)
        if failed:
            raise SystemExit('Regression threshold exceeded for ' + ', '.join(failed))

if __name__=='__main__': main()
