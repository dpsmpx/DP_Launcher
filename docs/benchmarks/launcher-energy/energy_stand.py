#!/usr/bin/env python3
"""Launcher A/B lab harness. Never treats virtual battery data as measured energy."""
import argparse
import csv
import json
import pathlib
import re
import shutil
import subprocess
import time
from decimal import Decimal as D

DP = 'com.dpsmpx.dplauncher'
XIAOMI = 'com.miui.home'


def adb(serial, *args):
    return subprocess.check_output(['adb', '-s', serial, *args], text=True, timeout=30).strip()


def probe(serial=None):
    result = {'adb': bool(shutil.which('adb')), 'emulator': bool(shutil.which('emulator')),
              'kvm': pathlib.Path('/dev/kvm').exists(), 'powercap': pathlib.Path('/sys/class/powercap').exists(),
              'target': None, 'energy_status': 'BLOCKED: no calibrated physical meter'}
    if not result['adb'] or not serial:
        return result
    def shell(*args):
        return adb(serial, 'shell', *args)
    target = {'model': shell('getprop', 'ro.product.model'), 'fingerprint': shell('getprop', 'ro.build.fingerprint'),
              'virtual': serial.startswith('emulator-') or shell('getprop', 'ro.kernel.qemu') == '1' or shell('getprop', 'ro.boot.qemu') == '1',
              'packages': {}}
    for pkg in (DP, XIAOMI):
        dump = shell('dumpsys', 'package', pkg)
        name = re.search(r'(?m)^\s*versionName=(.+)$', dump)
        code = re.search(r'(?m)^\s*versionCode=(\d+)', dump)
        target['packages'][pkg] = {'versionName': name.group(1).strip(), 'versionCode': code.group(1)} if name and code else None
    result['target'] = target
    if target['virtual']:
        result['energy_status'] = 'BLOCKED: virtual battery is not physical energy'
    return result


def run_workload(args):
    info = probe(args.serial)
    target = info['target']
    if not args.lab or not target or not all(target['packages'].values()):
        raise ValueError('Explicit disposable lab and both identified launchers required')
    if target['fingerprint'] != args.fingerprint:
        raise ValueError('Firmware fingerprint mismatch')
    for pkg, expected in ((DP, args.dp_version), (XIAOMI, args.xiaomi_version)):
        if target['packages'][pkg]['versionName'] != expected:
            raise ValueError('Version mismatch: ' + pkg)
    def shell(*parts):
        return adb(args.serial, 'shell', *parts)
    home = shell('cmd', 'package', 'resolve-activity', '--brief', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME').splitlines()[-1]
    if not home.startswith(args.package + '/'):
        raise ValueError('Select tested launcher as default HOME on isolated lab device first')
    def start(package, *intent):
        output = shell('am', 'start', '-W', *intent, '-p', package)
        if not re.search(r'(?m)^Status: ok\s*$', output):
            raise ValueError('Activity start failed: ' + package)
    def desktop():
        start(args.package, '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME')
    def background():
        start('com.android.settings', '-a', 'android.settings.SETTINGS')
    desktop()
    if args.mode == 'background':
        background()
    time.sleep(args.warmup)
    start_ns = time.monotonic_ns()
    if args.mode == 'background':
        time.sleep(args.duration)
    else:
        for _ in range(args.cycles):
            background(); time.sleep(args.dwell); desktop(); time.sleep(args.dwell)
    end_ns = time.monotonic_ns()
    result = {'identity': target, 'package': args.package, 'mode': args.mode, 'start_ns': start_ns, 'end_ns': end_ns,
              'warmup_s': args.warmup, 'duration_requested_s': args.duration if args.mode == 'background' else None,
              'cycles': args.cycles if args.mode == 'active' else None, 'dwell_s': args.dwell if args.mode == 'active' else None,
              'energy_status': info['energy_status']}
    pathlib.Path(args.output).write_text(json.dumps(result, indent=2) + '\n')


def integrate(trace, start_ns, end_ns, max_gap_ns):
    """Integrate actual meter samples; no extrapolation, no simulated battery."""
    if start_ns >= end_ns or max_gap_ns <= 0:
        raise ValueError('Invalid interval or sample gap')
    rows = []
    with open(trace, newline='') as stream:
        for row in csv.DictReader(stream):
            t, v, i = int(row['monotonic_ns']), D(row['voltage_V']), D(row['current_A'])
            if not v.is_finite() or not i.is_finite() or v <= 0 or i < 0 or (rows and t <= rows[-1][0]):
                raise ValueError('Invalid or nonmonotonic meter sample')
            rows.append((t, v, i))
    if len(rows) < 2 or rows[0][0] > start_ns or rows[-1][0] < end_ns:
        raise ValueError('Meter trace does not cover workload')
    joules = coulombs = D(0)
    for (t0, v0, i0), (t1, v1, i1) in zip(rows, rows[1:]):
        left, right = max(t0, start_ns), min(t1, end_ns)
        if right <= left:
            continue
        if t1-t0 > max_gap_ns:
            raise ValueError('Missing meter samples inside workload')
        a, b = D(left-t0)/D(t1-t0), D(right-t0)/D(t1-t0)
        p0, p1 = v0*i0, v1*i1
        dt = D(right-left)/D(10**9)
        joules += (p0 + (p1-p0)*a + p0 + (p1-p0)*b)*dt/2
        coulombs += (i0 + (i1-i0)*a + i0 + (i1-i0)*b)*dt/2
    duration = D(end_ns-start_ns)/D(10**9)
    return {'duration_s': str(duration), 'energy_mWh': str(joules/D('3.6')),
            'charge_mAh': str(coulombs/D('3.6')), 'mean_power_mW': str(joules/duration*1000),
            'method': 'trapezoidal integration of supplied meter samples; instrument uncertainty not inferred'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('probe'); p.add_argument('--serial')
    w = sub.add_parser('workload'); w.add_argument('--serial', required=True); w.add_argument('--lab', action='store_true')
    for field in ('fingerprint', 'dp-version', 'xiaomi-version', 'output'):
        w.add_argument('--'+field, required=True)
    w.add_argument('--package', required=True, choices=(DP, XIAOMI)); w.add_argument('--mode', required=True, choices=('background','active'))
    w.add_argument('--warmup', type=int, default=120); w.add_argument('--duration', type=int, default=1800)
    w.add_argument('--cycles', type=int, default=60); w.add_argument('--dwell', type=int, default=5)
    m = sub.add_parser('integrate'); m.add_argument('--run', required=True); m.add_argument('--trace', required=True)
    m.add_argument('--meter-id', required=True); m.add_argument('--max-gap-ns', required=True, type=int)
    args = parser.parse_args()
    if args.command == 'probe':
        print(json.dumps(probe(args.serial), indent=2))
    elif args.command == 'workload':
        if min(args.warmup, args.duration, args.cycles, args.dwell) <= 0:
            parser.error('Intervals must be positive')
        run_workload(args)
    else:
        record = json.loads(pathlib.Path(args.run).read_text())
        if record['identity']['virtual'] is not False:
            parser.error('No physical energy result for virtual workloads')
        result = integrate(args.trace, record['start_ns'], record['end_ns'], args.max_gap_ns)
        print(json.dumps({'meter_id': args.meter_id, 'measurement': result}, indent=2))


if __name__ == '__main__':
    main()
