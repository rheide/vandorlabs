#!/usr/bin/env python3
"""Exercise mounted native Maxwell Flight from runway through virtual transit and touchdown."""
import argparse
import os
from pathlib import Path
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument('--journeymap', type=Path, help='Check onboard high-flight coordinates with an installed JourneyMap jar')
    modes.add_argument('--runway-glide', action='store_true', help='check fuel-out wheel contact and rollout')
    modes.add_argument('--restart', action='store_true')
    modes.add_argument('--impact', choices=('all', 'hover', 'runway'), nargs='?', const='all')
    modes.add_argument('--arrival', choices=('cold', 'warm'), help='keep the mounted geographic route moving during descent')
    modes.add_argument('--visual-arrival', action='store_true', help='check the seed view through physical terrain mesh upload')
    modes.add_argument('--normal-terrain', action='store_true')
    modes.add_argument('--cabin', action='store_true', help='walk, jump and reseat in a geographically moving hull')
    modes.add_argument('--group', action='store_true', help='check passenger boarding, seat restoration and group terrain handoff')
    modes.add_argument('--engine-menu', action='store_true')
    modes.add_argument('--dual-maxwell', action='store_true')
    modes.add_argument('--thrusters', action='store_true')
    modes.add_argument('--speed-autopilot', action='store_true')
    modes.add_argument('--split-controls', action='store_true', help='use independent carried Status and Speed Autopilot halves')
    args = parser.parse_args()
    properties = ['vandorlabs.vehicleFlightChecks=true']
    if args.journeymap:
        output = run_connected_player('vehicle-flight', args.xvfb, properties + ['vandorlabs.vehicleJourneyMap=true'],
                                      client_mods=[args.journeymap],
                                      client_markers=['installed JourneyMap geographic map and waypoint positions PASS'])
        print('Native JourneyMap high-flight check passed: ' + str(output), flush=True)
    elif args.restart:
        saved = run_connected_player('vehicle-flight-write', args.xvfb, properties + ['vandorlabs.vehicleFlightRestart=write'])
        output = run_connected_player('vehicle-flight-read', args.xvfb, properties + ['vandorlabs.vehicleFlightRestart=read'],
                                      saved_world=saved / 'server' / 'world')
        print('Native Maxwell high-flight and mounted cold restart passed: ' + str(output), flush=True)
    elif args.dual_maxwell:
        output = run_connected_player('dual-maxwell', args.xvfb, ['vandorlabs.dualMaxwellChecks=true'])
        print('Native dual Maxwell throttle and Flight envelope passed: ' + str(output), flush=True)
    elif args.speed_autopilot or args.split_controls:
        properties.append('vandorlabs.vehicleSpeedAutopilot=true')
        if args.split_controls:
            properties.append('vandorlabs.vehicleSplitControls=true')
        output = run_connected_player('vehicle-speed-autopilot', args.xvfb,
                                      properties)
        print('Native Speed Autopilot passed: ' + str(output), flush=True)
    elif args.thrusters:
        output = run_connected_player('vehicle-flight', args.xvfb, properties + ['vandorlabs.vehicleFlightThrusters=true'])
        print('Native joined thruster Flight and low approach passed: ' + str(output), flush=True)
    elif args.engine_menu:
        if args.xvfb:
            os.environ.setdefault('ALSOFT_DRIVERS', 'null')
        output = run_connected_player('vehicle-engine', args.xvfb, properties + ['vandorlabs.carriedEngineMenu=true'])
        print('Native carried Maxwell settings and purge passed: ' + str(output), flush=True)
    elif args.impact:
        variants = ('hover', 'runway') if args.impact == 'all' else (args.impact,)
        for variant in variants:
            output = run_connected_player('vehicle-flight-impact-' + variant, args.xvfb,
                                          properties + ['vandorlabs.vehicleFlightImpact=' + variant])
            print('Native Flight hull impact (' + variant + ') passed: ' + str(output), flush=True)
    elif args.arrival or args.visual_arrival:
        arrival = args.arrival or 'cold'
        properties += ['vandorlabs.vehicleFlightArrival=' + arrival, 'vandorlabs.vehicleFlightNormalTerrain=true']
        if args.visual_arrival:
            properties.append('vandorlabs.vehicleFlightVisualArrival=true')
        output = run_connected_player('vehicle-flight', args.xvfb, properties, world_seed=20261122,
                                      render_distance=18 if args.visual_arrival else 2)
        print(f'Native Maxwell {arrival} arrival passed: {output}', flush=True)
    elif args.normal_terrain:
        output = run_connected_player('vehicle-flight', args.xvfb, properties + ['vandorlabs.vehicleFlightNormalTerrain=true'],
                                      world_seed=20261122)
        print('Native Maxwell flight and multicolor terrain passed: ' + str(output), flush=True)
    else:
        if args.runway_glide:
            properties.append('vandorlabs.flightRunwayGlide=true')
        if args.cabin:
            properties.append('vandorlabs.vehicleFlightCabin=true')
        if args.group:
            properties.append('vandorlabs.vehicleFlightGroup=true')
        output = run_connected_player('vehicle-flight', args.xvfb, properties)
        print('Native Maxwell player flight passed: ' + str(output), flush=True)


if __name__ == '__main__':
    main()
