package com.vandorlabs.vehicle;

import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.physics.FlightTuning;
import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

/** One controller's preflight measurements and the carried craft's current propulsion. */
public final class VehicleFlightReadout {
    public static final VehicleFlightReadout EMPTY = new VehicleFlightReadout(0, 0, 0, 0, 0, 0, 0, false, 0);
    public final int drives, fuel, capacity, thrusters;
    public final double mass, effectiveMass, thrust, ratedThrust;
    public final boolean partialMass;

    public VehicleFlightReadout(int drives, int fuel, int capacity, double mass, double effectiveMass, double thrust, double ratedThrust, boolean partialMass) {
        this(drives, fuel, capacity, mass, effectiveMass, thrust, ratedThrust, partialMass, 0);
    }

    public VehicleFlightReadout(int drives, int fuel, int capacity, double mass, double effectiveMass, double thrust, double ratedThrust, boolean partialMass, int thrusters) {
        this.thrusters = thrusters;
        this.drives = drives;
        this.fuel = fuel;
        this.capacity = capacity;
        this.mass = mass;
        this.effectiveMass = effectiveMass;
        this.thrust = thrust;
        this.ratedThrust = ratedThrust;
        this.partialMass = partialMass;
    }

    public double takeoffMass() { return FlightEnvelope.takeoffMass(thrust); }
    /** Maxwell burn multiplier for the current weight and thrust; see {@link FlightEnvelope#burnLoadFactor}. */
    public double burnLoadFactor() { return FlightEnvelope.burnLoadFactor(effectiveMass, thrust); }
    public double takeoffAcceleration() { return FlightEnvelope.takeoffAcceleration(effectiveMass, thrust); }
    /** Flying on vehicle thrusters with no Maxwell Drive: below the seed view and slow. */
    public boolean thrusterOnly() { return drives == 0 && thrusters > 0; }
    public double maximumAltitude() { return capAltitude(FlightEnvelope.maximumAltitude(effectiveMass, thrust)); }
    public boolean canFly() { return FlightEnvelope.canFly(effectiveMass, thrust); }
    /** Maximum three-dimensional speed for geographic flight and orbit, in blocks per tick. */
    static final double HIGH_FLIGHT_SPEED_LIMIT = 2.5;
    public double cruiseSpeed(double altitude) { return capSpeed(FlightEnvelope.reserveCruiseSpeed(altitude, effectiveMass, thrust)); }

    public double projectedAltitude(double dimensionCeiling) {
        return Math.max(0, Math.min(dimensionCeiling, capAltitude(FlightEnvelope.maximumAltitude(effectiveMass, ratedThrust))));
    }

    public double projectedSpeed(double dimensionCeiling) {
        double ceiling = projectedAltitude(dimensionCeiling);
        return ceiling == 0 ? 0 : capSpeed(FlightEnvelope.reserveCruiseSpeed(ceiling, effectiveMass, ratedThrust));
    }
    private double capAltitude(double altitude) { return thrusterOnly() ? Math.min(altitude, FlightTuning.THRUSTER_ONLY_CEILING) : altitude; }
    private double capSpeed(double speed) { return Math.min(speed, thrusterOnly() ? FlightTuning.THRUSTER_ONLY_MAX_SPEED : HIGH_FLIGHT_SPEED_LIMIT); }

    private static double liftUnits(VehicleStructure structure) {
        double units = 0;
        for (VehicleStructure.Cell cell : structure.liftCells) {
            if (!structure.isActive(cell.pos)) continue;
            String name = cell.state.getBlock().getRegistryName().getResourcePath();
            double joined = PropulsionGroups.efficiency(structure, cell.pos);
            if (name.startsWith("antigravity_plate")) units += FlightTuning.PLATE_FLIGHT_LIFT_UNITS * joined;
            if (name.startsWith("repulsor_array")) units += FlightTuning.REPULSOR_FLIGHT_LIFT_UNITS * joined;
        }
        return units;
    }

    public static double effectiveWeight(VehicleStructure structure, double mass) {
        return FlightEnvelope.effectiveMass(mass, liftUnits(structure));
    }

    static final class Sampler {
        private VehicleStructure structure;
        private VehicleWorld view;
        private double liftUnits;
        private VehicleWeight estimate;
        private double mass;
        private boolean partial;
        private long nextMeasure, lastMeasure;

        void inventoryDirty(long now) {
            nextMeasure = Math.min(nextMeasure, Math.max(now, lastMeasure + 20));
        }

        VehicleFlightReadout sample(VehicleWorld current, long now, double scannedMass, boolean scannedPartial) {
            if (current.structure.maxwellCells.isEmpty() && current.structure.liftCells.size()<3 && current.structure.activeThrusterCount()==0) return EMPTY;
            if (current != view || current.structure != structure) {
                boolean worldChanged = current != view;
                boolean topologyChanged = worldChanged || structure.cells.size() != current.structure.cells.size()
                        || !structure.bounds.equals(current.structure.bounds);
                view = current;
                structure = view.structure;
                liftUnits = liftUnits(structure);
                if (worldChanged) {
                    mass = scannedMass;
                    partial = scannedPartial;
                }
                if (topologyChanged) {
                    estimate = null;
                    nextMeasure = now;
                }
            }
            if (!current.parent.isRemote) {
                if (estimate == null && now >= nextMeasure) estimate = new VehicleWeight(structure, view);
                if (estimate != null && estimate.step(1024, System.nanoTime() + 1_000_000L)) {
                    VehicleWeight.Result result = estimate.result();
                    mass = result.units;
                    partial = result.incomplete;
                    estimate = null;
                    lastMeasure = now;
                    // Uncooperative foreign inventories do not always call markDirty.
                    nextMeasure = now + 200;
                }
            }
            int count = 0, fuel = 0, capacity = 0;
            double thrust = 0, ratedThrust = 0;
            for (VehicleStructure.Cell cell : structure.maxwellCells) {
                BlockPos pos=cell.pos;
                if(!structure.isActive(pos))continue;
                TileEntity tile = view.getTileEntity(pos);
                if (!(tile instanceof TileEntityConstructor)) continue;
                TileEntityConstructor drive = (TileEntityConstructor) tile;
                if (!drive.maxwell() || !drive.formed()) continue;
                count++;
                double fullThrust = drive.maxwellThrustUnits();
                ratedThrust += fullThrust;
                fuel += drive.maxwellFuel();
                capacity += drive.maxwellCapacity();
                if (drive.maxwellFuel() > 0) {
                    int throttle=current.parent.isRemote&&drive.screenSettings().redstone?drive.maxwellActiveLevel():drive.maxwellThrustLevel(true);
                    thrust += fullThrust * throttle / 15;
                }
            }
            // Vehicle thrusters add a small share of a Maxwell thrust unit each; they need no fuel.
            int thrusters = structure.activeThrusterCount();
            double thrusterThrust = PropulsionGroups.effectiveThrusters(structure) * FlightTuning.THRUSTER_FLIGHT_THRUST;
            thrust += thrusterThrust;
            ratedThrust += thrusterThrust;
            return new VehicleFlightReadout(count, fuel, capacity, mass, FlightEnvelope.effectiveMass(mass, liftUnits), thrust, ratedThrust, partial, thrusters);
        }
    }

    public static VehicleFlightReadout preview(VehicleStructure structure, net.minecraft.world.World world, double mass, boolean partial) {
        return structure==null||structure.maxwellCells.isEmpty()&&structure.liftCells.isEmpty()&&structure.activeThrusterCount()==0?EMPTY:new Sampler().sample(new VehicleWorld(world,structure),0,mass,partial);
    }
}
