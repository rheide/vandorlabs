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
    parser.add_argument('--rigid-split', action='store_true')
    args = parser.parse_args()
    if args.rigid_split:
        rigid_split(args.xvfb)
        return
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


def rigid_split(xvfb):
    warm = run_connected_player('vehicle-coupler', xvfb, ['vandorlabs.vehicleCouplerChecks=split-assemble'])
    recovery = Path(artifact_directory(prefix='vehicle-rigid-split-', dir=ROOT / 'build/test-artifacts'))
    env = dict(os.environ, JAVA_HOME=str(jdk_home(21)))
    options = env.get('JAVA_TOOL_OPTIONS', '')

    def interrupted(phase, point):
        server = recovery / phase
        fixture_world(server, 0)
        shutil.copytree(warm / 'server/world', server / 'world')
        log = recovery / f'{phase}.log'
        run(command('runServer', '-PmodernServerRunDirectory=' + str(server)), log,
            f'[vandorlabs][vehicle-coupler-player] split crash {point}',
            dict(env, JAVA_TOOL_OPTIONS=options + f' -Dvandorlabs.cellJournalFaults=true -Dvandorlabs.vehicleCouplerChecks={phase}'))
        if 'Stopping server' in log.read_text(errors='replace'):
            raise AssertionError(f'Rigid split reached graceful shutdown before the interruption: {log}')
        return server

    armed = interrupted('split-crash-checkpoint', 'checkpoint-durable')
    driven = run_connected_player('vehicle-coupler', xvfb, ['vandorlabs.vehicleCouplerChecks=split-drive'],
                                  saved_world=armed / 'world')
    applied = interrupted('split-crash-applied', 'committed-durable')
    run(command('runServer', '-PmodernServerRunDirectory=' + str(applied)), recovery / 'committed-restart.log',
        '[vandorlabs][vehicle-coupler-player] split committed cold PASS',
        dict(env, JAVA_TOOL_OPTIONS=options + ' -Dvandorlabs.vehicleCouplerChecks=split-committed'))
    print(f'Rigid split passed: assembly {warm}, cold rollback and both driving paths {driven}, recovery {recovery}', flush=True)


if __name__ == '__main__':
    main()
