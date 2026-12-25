"""Run with Python 3 and adb on PATH. Set Home as startup tab and unlock the phone first.
This force-stops Kiwami five times. Finish playback and downloads before testing.
Use the same device, refresh rate, cached library and release build type for each comparison.
"""
from pathlib import Path
import argparse, re, statistics, subprocess, time, json

def shell(*args):
    return subprocess.check_output(['adb', 'shell', *map(str,args)],text=True,timeout=60).replace('\r','')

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

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--package',choices=['nox.kiwami','nox.kiwami.beta'],default='nox.kiwami')
    parser.add_argument('--output',type=Path,help='Save metrics as JSON')
    parser.add_argument('--baseline',type=Path,help='Compare against a saved run on this phone')
    args=parser.parse_args()
    pkg=args.package
    baseline=json.loads(args.baseline.read_text()) if args.baseline else None
    device=shell('getprop','ro.product.model').strip()
    if baseline and (device,pkg)!=(baseline['device'],baseline['package']):
        raise SystemExit('Use the same phone model and app package for comparison')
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
        focus=shell('dumpsys','window','windows')
        if not any(pkg in l and 'MainActivity' in l for l in focus.splitlines() if 'mCurrentFocus' in l or 'mFocusedApp' in l):
            raise SystemExit('Cannot confirm Kiwami is in front. Stopped before swipe.')
        shell('dumpsys','gfxinfo',pkg,'reset')
        y=int(height*.19)*direction
        shell('input','swipe',width//2,height//2+y,width//2,height//2-y,480)
        time.sleep(.55)
        frames.update(sample(pkg))
    if not frames: raise SystemExit('No frame timings available')
    values=sorted(frames.values())
    metrics=dict(device=device,package=pkg,
        launch_ms=startup,median_launch_ms=statistics.median(startup),sampled_frames=len(values),
        median_frame_ms=round(statistics.median(values),2),p95_frame_ms=round(values[(95*len(values)-1)//100],2),
        percent_over_16_67ms=round(100*sum(v>1000/60 for v in values)/len(values),1),
        pss_before_MiB=before,pss_after_MiB=memory(pkg))
    if baseline:
        keys=('median_launch_ms','median_frame_ms','p95_frame_ms','percent_over_16_67ms','pss_before_MiB','pss_after_MiB')
        metrics['change_from_baseline']={k:round(metrics[k]-baseline[k],2) for k in keys
                                         if metrics[k] is not None and baseline.get(k) is not None}
    result=json.dumps(metrics,indent=2)
    if args.output:
        args.output.write_text(result+'\n')
    print(result)

if __name__=='__main__': main()
