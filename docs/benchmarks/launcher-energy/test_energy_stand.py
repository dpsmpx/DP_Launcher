#!/usr/bin/env python3
"""Synthetic numerical regression only. Never reports launcher energy."""
import tempfile
import pathlib
from decimal import Decimal
from energy_stand import integrate

with tempfile.TemporaryDirectory() as d:
    p=pathlib.Path(d)/'synthetic.csv'
    p.write_text('monotonic_ns,voltage_V,current_A\n0,4,0.5\n1000000000,4,0.5\n2000000000,4,0.5\n')
    r=integrate(p,500000000,1500000000,1000000000)
    assert Decimal(r['mean_power_mW'])==2000
    assert Decimal(r['energy_mWh'])==Decimal(2)/Decimal('3.6')
    assert Decimal(r['charge_mAh'])==Decimal('0.5')/Decimal('3.6')
    for args in [(-1,1500000000,1000000000),(500000000,1500000000,999999999),(10,10,1000000000)]:
        try: integrate(p,*args)
        except ValueError: pass
        else: raise AssertionError(args)
    print('PASS: synthetic integration and 3 rejection cases (not device measurements)')
