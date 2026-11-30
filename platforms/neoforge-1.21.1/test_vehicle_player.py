#!/usr/bin/env python3
"""Exercise assembly, mounted input and parking with a connected Survival player."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts
from navigation_test_artifact import snapshot


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--taxi-axles', action='store_true', help='Measure a tricycle turn around its main axle')
    mode.add_argument('--turntable-taxi', action='store_true', help='Drive an assembled Taxi vehicle onto and off an upward Turntable')
    mode.add_argument('--turntable-taxi-occupied', action='store_true', help='Stay in the pilot seat during Turntable rotation')
    mode.add_argument('--cockpit-seat', choices=['forward', 'withdrawn'], help='Drive and park from a settled Cockpit')
    mode.add_argument('--advanced-seat', action='store_true', help='Drive and park from the four-cell Advanced Pilot Chair')
    mode.add_argument('--occupied-seats', action='store_true', help='Carry the seated pilot through assembly and parking')
    mode.add_argument('--emergency', action='store_true', help='Park from the carried Controller as its Creative owner')
    mode.add_argument('--vanilla-glass', action='store_true', help='carry and park clear, stained and tinted vanilla glass')
    mode.add_argument('--canopies', choices=['closed', 'open'], help='Carry and park a joined Long Canopy')
    mode.add_argument('--canopy-main-hud', choices=['canopy', 'front_canopy_glass'], help='Carry and park a main glazing HUD')
    mode.add_argument('--autonavigation', action='store_true', help='Follow marked vehicle waypoints in Taxi')
    mode.add_argument('--waypoint-controls', action='store_true', help='Configure and drive timed and redstone Waypoint departures')
    mode.add_argument('--waypoint-hover', action='store_true', help='Configure and fly a powered waypoint route with a Taxi arrival')
    mode.add_argument('--waypoint-block', action='store_true', help='Park as blocks and reassemble from a matching Waypoint pulse')
    mode.add_argument('--waypoint-staircase', action='store_true', help='Follow the exact diagonal staircase markers in Taxi')
    parser.add_argument('--cockpit-controls', action='store_true', help='Exercise the carried Cockpit’s mounted touch and throttle')
    mode.add_argument('--vehicle-chip', action='store_true', help='Write a parked craft to its mounted Vehicle Chip from the Controller')
    args = parser.parse_args()
    if args.cockpit_controls and not args.cockpit_seat:
        parser.error('--cockpit-controls requires --cockpit-seat')
    properties = ['vandorlabs.vehiclePlayerChecks=true']
    if args.cockpit_controls:
        properties.append('vandorlabs.vehicleCockpitControls=true')
    if args.taxi_axles:
        properties.append('vandorlabs.vehicleTaxiAxles=true')
    if args.turntable_taxi or args.turntable_taxi_occupied:
        properties.append('vandorlabs.vehicleTurntableTaxi=true')
    if args.turntable_taxi_occupied:
        properties.append('vandorlabs.vehicleTurntableTaxiOccupied=true')
    if args.occupied_seats:
        properties += ['vandorlabs.vehicleOccupiedSeats=true', 'vandorlabs.cellJournalFaults=true']
    if args.emergency:
        properties.append('vandorlabs.vehicleEmergencyPark=true')
    if args.autonavigation or args.waypoint_controls or args.waypoint_hover or args.waypoint_block or args.waypoint_staircase:
        properties.append('vandorlabs.vehicleAutonavigation=true')
    if args.waypoint_controls or args.waypoint_hover or args.waypoint_block:
        properties.append('vandorlabs.waypointControls=true')
    if args.vanilla_glass:
        properties.append('vandorlabs.vehicleVanillaGlass=true')
    if args.waypoint_hover:
        properties.append('vandorlabs.waypointHover=true')
    if args.waypoint_block:
        properties.append('vandorlabs.waypointBlock=true')
    if args.waypoint_staircase:
        properties.append('vandorlabs.waypointStaircase=true')
    if args.vehicle_chip:
        properties.append('vandorlabs.vehicleChipWrite=true')
    if args.canopies:
        properties.append('vandorlabs.vehicleCanopies=' + args.canopies)
    if args.canopy_main_hud:
        properties.append('vandorlabs.vehicleMainCanopyHud=' + args.canopy_main_hud)
    if args.advanced_seat or args.cockpit_seat:
        properties.append('vandorlabs.vehicleAdvancedSeat=true' if args.advanced_seat
                          else 'vandorlabs.vehicleCockpitSeat=' + args.cockpit_seat)
        with TemporaryDirectory(prefix='advanced-pilot-candidate-') as temporary:
            directory = Path(temporary)
            candidate = snapshot(directory, 'before')
            out = run_connected_player('vehicle', args.xvfb, properties,
                                       gradle=('-x', 'compileJava', '-x', 'compileSmokeJava', '-x', 'processResources'))
            (out / 'candidate-before.json').write_bytes((directory / 'candidate-before.json').read_bytes())
            snapshot(out, 'after', candidate, require_source_unchanged=False)
    else:
        out = run_connected_player('vehicle', args.xvfb, properties)
    print('Native vehicle player round trip passed: ' + str(out), flush=True)


if __name__ == '__main__':
    main()
