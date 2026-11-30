#!/usr/bin/env python3
"""Configure two real stationary Screen instruments and verify their cold world save."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory

from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts
from navigation_test_artifact import snapshot


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    parser.add_argument('--rows', action='store_true', help='Check the split Redstone picker and physical controls in one run')
    args = parser.parse_args()
    properties = ['vandorlabs.stationarySplitCheck=true']
    if args.rows:
        out = run_connected_player('stationary-split', args.xvfb,
                                   [*properties, 'vandorlabs.stationarySplitRows=true'], gradle=('--offline',))
        print(f'Stationary split Redstone rows passed: {out}', flush=True)
        return
    frozen = ('-x', 'compileJava', '-x', 'compileSmokeJava', '-x', 'processResources')
    with TemporaryDirectory(prefix='stationary-split-candidate-') as temporary:
        holder = Path(temporary)
        candidate = snapshot(holder, 'before')
        first = run_connected_player('stationary-split', args.xvfb, properties, gradle=frozen)
        cold = run_connected_player('stationary-split', args.xvfb, [*properties, 'vandorlabs.stationarySplitCold=true'],
                                    gradle=frozen, saved_world=first / 'server' / 'world')
        for out in (first, cold):
            (out / 'candidate-before.json').write_bytes((holder / 'candidate-before.json').read_bytes())
            snapshot(out, 'after', candidate, require_source_unchanged=False)
    print(f'Stationary split player checks passed: {first} and {cold}', flush=True)


if __name__ == '__main__':
    main()
