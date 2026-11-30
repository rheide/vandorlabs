#!/usr/bin/env python3
"""Configure both Navigation glass shapes and use their maps before and after assembly."""
import argparse
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    out = run_connected_player('glass-navigation', args.xvfb, ['vandorlabs.glassNavigationPlayer=true'])
    print('Native glass Navigation player passed: ' + str(out), flush=True)


if __name__ == '__main__':
    main()
