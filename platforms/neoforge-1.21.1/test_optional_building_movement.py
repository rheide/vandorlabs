#!/usr/bin/env python3
"""Real installed decorative states through native vehicle parking and Turntable restoration."""
import argparse
import os
from pathlib import Path

from native_test_artifacts import artifact_directory, retain_artifacts
from navigation_test_artifact import snapshot
from test_digitize import OPTIONAL_MOD_FIXTURES, optional_properties
from test_sampled_materials import fixture_world
from test_transmitter import ROOT, command, jdk_home, run


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--optional-mods-dir', type=Path, required=True)
    parser.add_argument('--focus', choices=('vehicle', 'turntable', 'client'))
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    if args.xvfb and (args.focus != 'client' or os.name == 'nt'):
        parser.error('--xvfb requires the client focus on Linux')
    base = ROOT / 'build/test-artifacts'
    base.mkdir(parents=True, exist_ok=True)
    out = Path(artifact_directory(prefix='optional-building-movement-', dir=base))
    frozen = snapshot(out, 'before')
    fixtures = dict(OPTIONAL_MOD_FIXTURES,
                    industrialrenewal=('industrialrenewal-1.21.1-0.23.0B02.jar',
                                       '7f35c67c0d2fdf3f48d28d675954cf7ff9425dd91ccacab34d05c50dc29fb3c1'),
                    ferritecore=('ferritecore-7.0.2-neoforge.jar',
                                 '235e2081dfe050d7642b0d432a786668f079168505ba5d6bf0ec70c962a36539'),
                    carpentersblocks=('carpenterblocksrevived-neoforge-0.1.4.jar',
                                     'b84b3edc7bcc7a5f46e7325a2e7f96e363d0f994ad438b0d088eb49aed094d8b'))
    properties = optional_properties(out, args.optional_mods_dir, fixtures)
    if args.focus == 'client':
        from connected_player_fixture import run_connected_player
        player_out = run_connected_player('turntable', args.xvfb,
                                          ('vandorlabs.turntableControllers=true', 'vandorlabs.turntablePlayerChecks=true',
                                           'vandorlabs.optionalTurntablePlayer=true', f'fml.modFoldersFile="{properties}"'),
                                          gradle=('-x', 'compileJava', '-x', 'compileSmokeJava', '-x', 'processResources'),
                                          client_markers=('[vandorlabs][turntable-player] optional hatch PASS',))
        snapshot(out, 'after', frozen)
        print('Installed Industrial Renewal Turntable player PASS ' + str(player_out), flush=True)
        return
    opts = os.environ.get('JAVA_TOOL_OPTIONS', '') + f' -Dfml.modFoldersFile="{properties}"'
    for phase in (args.focus,) if args.focus else ('vehicle', 'turntable'):
        game = out / phase
        fixture_world(game, 0)
        env = dict(os.environ, JAVA_HOME=str(jdk_home(21)),
                   JAVA_TOOL_OPTIONS=opts + ' -Dvandorlabs.turntableControllers=true -Dvandorlabs.optionalMovement=' + phase)
        run(command('runServer', '-PmodernServerRunDirectory=' + str(game),
                    '-x', 'compileJava', '-x', 'compileSmokeJava', '-x', 'processResources'),
            out / (phase + '.log'), '[vandorlabs][optional-movement] ' + phase + ' PASS', env)
    snapshot(out, 'after', frozen)
    print('Native optional structure movement PASS ' + str(out), flush=True)


if __name__ == '__main__':
    main()
