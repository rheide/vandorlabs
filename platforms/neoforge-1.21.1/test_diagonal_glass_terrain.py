#!/usr/bin/env python3
"""Compare native diagonal glazing geometry with and without the terrain owner."""
import argparse
from tempfile import TemporaryDirectory
from pathlib import Path

from connected_player_fixture import run_connected_player
from navigation_test_artifact import snapshot
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    parser.add_argument('--both', action='store_true', help='also capture the tile-rendered reference')
    args = parser.parse_args()
    with TemporaryDirectory(prefix='diagonal-glass-candidate-') as temporary:
        directory = Path(temporary)
        candidate = snapshot(directory, 'before')
        for baseline in ((False, True) if args.both else (False,)):
            output = run_connected_player('diagonal-glass-terrain', args.xvfb,
                                          ['vandorlabs.diagonalGlassTerrainFixture=true',
                                           f'vandorlabs.diagonalGlassTerrainOff={str(baseline).lower()}'],
                                          gradle=('-x', 'compileJava', '-x', 'compileSmokeJava', '-x', 'processResources'))
            (output / 'candidate-before.json').write_bytes((directory / 'candidate-before.json').read_bytes())
            snapshot(output, 'after', candidate, require_source_unchanged=False)
            mode = 'tile reference' if baseline else 'terrain'
            print(f'Native Diagonal Glass {mode} PASS {output}', flush=True)


if __name__ == '__main__':
    main()
