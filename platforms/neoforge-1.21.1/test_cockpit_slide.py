#!/usr/bin/env python3
"""Native Cockpit sliding seat through an actual rider and dedicated cold restart."""
import argparse
import os
from pathlib import Path
from tempfile import TemporaryDirectory

from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts
from navigation_test_artifact import snapshot
from test_transmitter import command, jdk_home, run


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    frozen = ('-x', 'compileJava', '-x', 'compileSmokeJava', '-x', 'processResources')
    with TemporaryDirectory(prefix='cockpit-slide-candidate-') as temporary:
        directory = Path(temporary)
        candidate = snapshot(directory, 'before')
        output = run_connected_player('cockpit-slide', args.xvfb, ['vandorlabs.cockpitSlideCheck=true'], gradle=frozen)
        (output / 'candidate-before.json').write_bytes((directory / 'candidate-before.json').read_bytes())
        env = dict(os.environ, JAVA_HOME=str(jdk_home(21)),
                   JAVA_TOOL_OPTIONS=os.environ.get('JAVA_TOOL_OPTIONS', '') + ' -Dvandorlabs.cockpitSlideCold=true')
        run(command('runServer', '-PmodernServerRunDirectory=' + str(output / 'server'), *frozen),
            output / 'cold.log', '[vandorlabs][cockpit-slide-cold] PASS', env)
        snapshot(output, 'after', candidate, require_source_unchanged=False)
    print('Native Cockpit slide connected and cold restart PASS ' + str(output), flush=True)


if __name__ == '__main__':
    main()
