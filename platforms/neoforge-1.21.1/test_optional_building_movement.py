#!/usr/bin/env python3
"""Real installed decorative states through native vehicle parking and Turntable restoration."""
import argparse
import os
from pathlib import Path

from native_test_artifacts import artifact_directory, retain_artifacts
from navigation_test_artifact import snapshot
from test_digitize import OPTIONAL_MOD_FIXTURES, YUUSHYA_FIXTURES, optional_properties
from test_sampled_materials import fixture_world
from test_transmitter import ROOT, command, jdk_home, run


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--optional-mods-dir', type=Path, required=True)
    parser.add_argument('--focus', choices=('vehicle', 'turntable', 'client'))
    hatches = parser.add_mutually_exclusive_group()
    hatches.add_argument('--engineering-hatch', action='store_true', help='Use the open steel trapdoor in the connected player scene')
    hatches.add_argument('--macaw-hatch', action='store_true', help='Use the open glass trapdoor in the connected player scene')
    hatches.add_argument('--yuushya', action='store_true', help='Use only Yuushya Townscape and Architectury')
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    if args.xvfb and (args.focus != 'client' or os.name == 'nt'):
        parser.error('--xvfb requires the client focus on Linux')
    base = ROOT / 'build/test-artifacts'
    base.mkdir(parents=True, exist_ok=True)
    out = Path(artifact_directory(prefix='optional-building-movement-', dir=base))
    frozen = snapshot(out, 'before')
    fixtures = dict(OPTIONAL_MOD_FIXTURES)
    if args.yuushya:
        fixtures = YUUSHYA_FIXTURES
    elif args.focus == 'client':
        hatch_mod = ('mcwtrpdoors' if args.macaw_hatch else
                     'immersiveengineering' if args.engineering_hatch else 'industrialrenewal')
        fixtures = {hatch_mod: fixtures[hatch_mod]}
    elif args.focus in (None, 'vehicle'):
        fixtures['pipez'] = ('pipez-neoforge-1.21.1-1.2.31.jar',
                             '9b37e922443ea3452daeacbfba4bcf69de07692183c4ee09f1d1e82c9fc5cc5f')
    properties = optional_properties(out, args.optional_mods_dir, fixtures)
    if args.focus == 'client':
        from connected_player_fixture import run_connected_player
        marker = 'Yuushya artwork PASS' if args.yuushya else 'optional hatch PASS'
        player_out = run_connected_player('turntable', args.xvfb,
                                          ('vandorlabs.turntableControllers=true', 'vandorlabs.turntablePlayerChecks=true',
                                           f'vandorlabs.engineeringHatch={str(args.engineering_hatch).lower()}',
                                           f'vandorlabs.macawHatch={str(args.macaw_hatch).lower()}',
                                           f'vandorlabs.optionalYuushya={str(args.yuushya).lower()}',
                                           'vandorlabs.optionalTurntablePlayer=true', f'fml.modFoldersFile="{properties}"'),
                                          gradle=('-x', 'compileJava', '-x', 'compileSmokeJava', '-x', 'processResources'),
                                          client_markers=('[vandorlabs][turntable-player] ' + marker,))
        snapshot(out, 'after', frozen)
        print('Installed decoration Turntable player PASS ' + str(player_out), flush=True)
        return
    opts = os.environ.get('JAVA_TOOL_OPTIONS', '') + f' -Dfml.modFoldersFile="{properties}"'
    if args.yuushya:
        opts += ' -Dvandorlabs.optionalYuushya=true'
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
