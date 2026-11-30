#!/usr/bin/env python3
"""Exercise the placed and carried Auxiliary Power Unit with a connected pilot."""
import argparse
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    output = run_connected_player('apu', args.xvfb, ['vandorlabs.apuChecks=true'])
    print('Native APU placed and carried checks passed: ' + str(output), flush=True)


if __name__ == '__main__':
    main()
