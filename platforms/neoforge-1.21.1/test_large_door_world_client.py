#!/usr/bin/env python3
"""Focused actual canonical Large Door player placement, renderer/culling, reader dialog and harvest."""
import argparse
import os
from pathlib import Path
import socket
import tempfile
import time
from test_cube import ROOT, command, run, launch, stop, check_log, jdk_home
from test_sampled_materials import fixture_world
from native_test_artifacts import artifact_directory, retain_artifacts


@retain_artifacts
def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb',action='store_true')
    focus=parser.add_mutually_exclusive_group()
    focus.add_argument('--joins-only',action='store_true',help='Run joined door rendering and the real Join editor.')
    focus.add_argument('--horizontal-only',action='store_true',help='Run the side-mounted scenarios and arm travel only.')
    focus.add_argument('--iris-only',action='store_true',help='Check Iris finishes, blade counts, opening choices and world rendering.')
    args=parser.parse_args()
    phase='large-door-world-client-iris' if args.iris_only else 'large-door-world-client-joined' if args.joins_only else 'large-door-world-client-horizontal' if args.horizontal_only else 'large-door-world-client'
    if args.xvfb and os.name=='nt':parser.error('--xvfb requires Linux')
    env=dict(os.environ,JAVA_HOME=str(jdk_home(21)))
    env.pop("VANDOR_DOOR_RESOURCE_CHECK",None)
    base=ROOT/'build/test-artifacts';base.mkdir(parents=True,exist_ok=True)
    output=Path(artifact_directory(prefix='large-door-world-client-',dir=base))
    with socket.socket() as listener:listener.bind(('127.0.0.1',0));port=listener.getsockname()[1]
    saved=output/'server';fixture_world(saved,port);server_log=output/'server.log'
    server=launch(command('runServer','-PmodernServerRunDirectory='+str(saved),'-PtransmitterPhase='+phase),server_log,env)
    try:
        deadline=time.monotonic()+120
        while 'Done (' not in server_log.read_text(errors='replace'):
            if server.poll() is not None or time.monotonic()>deadline:raise RuntimeError('Door target fixture startup failed: '+str(server_log))
            time.sleep(.5)
        client=output/'client';client.mkdir()
        (client/'options.txt').write_text('guiScale:2\ntutorialStep:none\nrenderDistance:2\nsimulationDistance:5\nmaxFps:60\nentityShadows:false\nonboardAccessibility:false\n')
        client_command=command('runClient','-PtransmitterPhase='+phase,'-PmatterClientPort='+str(port),'-PmodernClientRunDirectory='+str(client))
        if args.xvfb:client_command=['xvfb-run','-a','-s','-screen 0 1280x720x24']+client_command;env=dict(env,LIBGL_ALWAYS_SOFTWARE='1')
        run(client_command,output/'client.log','[vandorlabs][large-door-world-client] client PASS',env)
        deadline=time.monotonic()+30
        while '[vandorlabs][large-door-world-client] logout PASS' not in server_log.read_text(errors='replace'):
            if server.poll() is not None or time.monotonic()>deadline:raise RuntimeError('Authoritative logout missing: '+str(server_log))
            time.sleep(.1)
        markers=['horizontal-south','horizontal-west','horizontal-north','horizontal-east','horizontal-arm','logout']
        if args.iris_only:markers=['placement','iris-settings','iris-open','joined-iris','logout']
        elif args.joins_only:markers=['join-editor','logout']
        elif not args.horizontal_only:
            markers+=['placement','configuration','reader-insert','reader-eject','motion','configured-pick','harvest']
        for marker in markers:check_log(server_log,'[vandorlabs][large-door-world-client] '+marker+' PASS')
    finally:stop(server)
    deadline=time.monotonic()+30
    while time.monotonic()<deadline and 'All dimensions are saved' not in (saved/'logs/latest.log').read_text(errors='replace'):time.sleep(.1)
    check_log(saved/'logs/latest.log','All dimensions are saved')
    from PIL import Image,ImageChops
    if args.iris_only:
        shots=client/'screenshots'
        def pixels(a,b):
            with Image.open(shots/a) as first, Image.open(shots/b) as second:
                diff=ImageChops.difference(first.convert('RGB'),second.convert('RGB'))
                return sum(max(rgb)>20 for rgb in diff.getdata())
        for a,b in [('iris-closed.png','iris-open.png'),('iris-open.png','iris-open-no-renderer.png'),('iris-joined-closed.png','iris-joined-open.png')]:
            delta=pixels(a,b)
            if delta<1500:raise AssertionError(f'{a} and {b} differ by only {delta} pixels')
        print('Native Iris editor and rendered closed/open/parked blades PASS '+str(output),flush=True)
        return
    if args.joins_only:
        positive=Image.open(client/'screenshots/joined-large-positive.png').convert('RGB')
        negative=Image.open(client/'screenshots/joined-large-negative.png').convert('RGB')
        diff=ImageChops.difference(positive,negative)
        mask=diff.point(lambda value:255 if value>12 else 0)
        pixels=sum(max(value)>12 for value in diff.getdata())
        bounds=mask.getbbox()
        if pixels<2000 or not bounds or bounds[2]-bounds[0]<200 or bounds[3]-bounds[1]<200:
            raise AssertionError(f'Joined Large Door did not draw the full aperture: {pixels} pixels in {bounds}')
        stretched=Image.open(client/'screenshots/joined-art-stretch.png').convert('RGB')
        tiled=Image.open(client/'screenshots/joined-art-tiled.png').convert('RGB')
        changed=sum(max(pixel)>16 for pixel in ImageChops.difference(stretched,tiled).getdata())
        if changed<2000:
            raise AssertionError(f'Joined 2x2 native leaf artwork did not repeat: {changed} changed pixels')
        diff.save(output/'joined-large-difference.png')
        print(f'Joined Large Door actual renderer PASS {pixels} changed pixels in {bounds}: {output}',flush=True)
        return
    if not args.horizontal_only:
        positive=Image.open(client/'screenshots/canonical-large-upper-positive.png').convert('RGB');negative=Image.open(client/'screenshots/canonical-large-upper-negative.png').convert('RGB')
        if positive.size!=negative.size:raise AssertionError('Culling capture sizes differ')
        diff=ImageChops.difference(positive,negative);mask=diff.point(lambda value:255 if value>12 else 0);pixels=sum(any(channel>0 for channel in pixel) for pixel in mask.getdata())
        if pixels<200:raise AssertionError('Actual canonical BER upper-body capture is empty vs disabled renderer: '+str(pixels)+' pixels')
        diff.save(output/'canonical-large-upper-difference.png');(output/'culling-report.txt').write_text('Changed pixels vs disabled renderer: '+str(pixels)+'\n')
        print('Canonical Large upper-only renderer mask PASS pixels='+str(pixels),flush=True)
    for facing in range(4):
        positive=Image.open(client/f'screenshots/horizontal-large-{facing}-positive.png').convert('RGB')
        negative=Image.open(client/f'screenshots/horizontal-large-{facing}-negative.png').convert('RGB')
        diff=ImageChops.difference(positive,negative)
        pixels=sum(max(pixel)>12 for pixel in diff.getdata())
        if pixels<200:raise AssertionError(f'Horizontal Large Door facing {facing} has only {pixels} rendered pixels')
        opened=Image.open(client/f'screenshots/horizontal-large-{facing}-open.png').convert('RGB')
        motion=ImageChops.difference(positive,opened)
        motion_pixels=sum(max(pixel)>12 for pixel in motion.getdata())
        if motion_pixels<3000:raise AssertionError(f'Horizontal Sliding Split facing {facing} did not move both leaves visibly')
        diff.save(output/f'horizontal-large-{facing}-difference.png')
        print(f'Horizontal Large Door actual renderer PASS facing={facing} changedPixels={pixels} splitMotionPixels={motion_pixels}',flush=True)
    print('Native canonical Large Door world client focused checks PASS (development classpath/software rendering): '+str(output),flush=True)


if __name__=='__main__':main()
