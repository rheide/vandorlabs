#!/usr/bin/env python3
"""Place, edit, drag and remount a native Display Arm as a connected player."""
import argparse
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    output = run_connected_player('display-arm', args.xvfb, ['vandorlabs.displayArmPlayer=true'])
    print('Native connected Display Arm passed: ' + str(output), flush=True)


if __name__ == '__main__':
    main()
