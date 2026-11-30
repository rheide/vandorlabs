#!/usr/bin/env python3
"""Render a written Vehicle Chip in the real Programmer menu and world display."""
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
    args = parser.parse_args()
    with TemporaryDirectory(prefix='programmer-preview-candidate-') as run:
        directory = Path(run)
        before = snapshot(directory, 'before')
        out = run_connected_player('programmer-vehicle-preview', args.xvfb, ['vandorlabs.programmerVehiclePreviewCheck=true'],
                                   gradle=('-x', 'compileJava', '-x', 'compileSmokeJava', '-x', 'processResources'))
        (out / 'candidate-before.json').write_bytes((directory / 'candidate-before.json').read_bytes())
        snapshot(out, 'after', before, require_source_unchanged=False)
    print('Native Programmer vehicle preview passed: ' + str(out), flush=True)


if __name__ == '__main__':
    main()
