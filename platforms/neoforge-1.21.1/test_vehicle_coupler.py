#!/usr/bin/env python3
"""Attach cargo through a live Coupler, then restart and release the parked section."""
import argparse
import os
from pathlib import Path
import shutil
from connected_player_fixture import run_connected_player
from native_test_artifacts import artifact_directory, retain_artifacts
from test_sampled_materials import fixture_world
from test_transmitter import ROOT, command, jdk_home, run


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    warm = run_connected_player('vehicle-coupler', args.xvfb, ['vandorlabs.vehicleCouplerChecks=attach'])
    recovery = Path(artifact_directory(prefix='vehicle-coupler-recovery-', dir=ROOT / 'build/test-artifacts'))
    interrupted = recovery / 'server'
    fixture_world(interrupted, 0)
    shutil.copytree(warm / 'server/world', interrupted / 'world')
    crash = recovery / 'crash-detach.log'
    env = dict(os.environ, JAVA_HOME=str(jdk_home(21)),
               JAVA_TOOL_OPTIONS=os.environ.get('JAVA_TOOL_OPTIONS', '')
               + ' -Dvandorlabs.cellJournalFaults=true -Dvandorlabs.vehicleCouplerChecks=crash-detach')
    mark = '[vandorlabs][vehicle-coupler-player] crash after both detachment checkpoints'
    run(command('runServer', '-PmodernServerRunDirectory=' + str(interrupted)), crash, mark, env)
    if 'Stopping server' in crash.read_text(errors='replace'):
        raise AssertionError(f'Coupler fixture reached graceful shutdown: {crash}')
    cold = run_connected_player('vehicle-coupler', args.xvfb, ['vandorlabs.vehicleCouplerChecks=detach'],
                                saved_world=interrupted / 'world')
    print(f'Native Coupler transfer checks passed: attach {warm}, cold release {cold}', flush=True)


if __name__ == '__main__':
    main()
