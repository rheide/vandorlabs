package com.vandorlabs.gear.core;

/**
 * Shared animation math, in block units. The top extender is local block 0.
 * The mounting cap AND outer sleeve stay outside the moving transform.
 * Pure Java 8, with no client, Forge or OpenGL dependencies.
 */
public final class GearMotion {
    public static final double PIVOT_X = 0.5;
    public static final double PIVOT_Y = 9.0 / 16.0;
    public static final double PIVOT_Z = 0.5;
    public static final double RETRACTED_FOOT_Y = 3.0 / 16.0;
    public static final double FOOT_SOCKET_Y = 5.0 / 16.0;
    public static final double ROD_TOP_Y = 9.0 / 16.0;
    /** Authored elbow centre; the lower link turns while the upper link remains mounted. */
    public static final double MIDDLE_HINGE_OFFSET = 10*Math.tan(Math.PI/8)/16;
    public static double middlePivotY(int height,double socketOffset){return PIVOT_Y+(-1/16D-PIVOT_Y)*(height-socketOffset+.25)/1.25;}

    public enum Mode {
        STATIC,
        EXTEND,
        ROTATE,
        /** A rigid swinging arm with a counter-rotating lower foot swivel. */
        ROTATE_LEVEL
    }

    /** World-cardinal destination of the foot as it folds upward by 90 degrees. */
    public enum Direction {
        NORTH(1, 0), EAST(0, 1), SOUTH(-1, 0), WEST(0, -1);

        private final int axisX;
        private final int axisZ;

        Direction(int axisX, int axisZ) {
            this.axisX = axisX;
            this.axisZ = axisZ;
        }

        public int axisX() { return axisX; }
        public int axisY() { return 0; }
        public int axisZ() { return axisZ; }
    }

    private GearMotion() { }

    public static final class Vec {
        public final double x;
        public final double y;
        public final double z;

        public Vec(double x, double y, double z) {
            requireFinite(x, "x");
            requireFinite(y, "y");
            requireFinite(z, "z");
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public String toString() { return "(" + x + "," + y + "," + z + ")"; }
    }

    /** Axis-aligned bounds, useful for preview and expanded TESR render bounds. */
    public static final class Bounds {
        public final double minX;
        public final double minY;
        public final double minZ;
        public final double maxX;
        public final double maxY;
        public final double maxZ;

        public Bounds(double minX, double minY, double minZ,
                      double maxX, double maxY, double maxZ) {
            requireFinite(minX, "minX");
            requireFinite(minY, "minY");
            requireFinite(minZ, "minZ");
            requireFinite(maxX, "maxX");
            requireFinite(maxY, "maxY");
            requireFinite(maxZ, "maxZ");
            if (minX > maxX || minY > maxY || minZ > maxZ) {
                throw new IllegalArgumentException("Bounds minimum exceeds maximum.");
            }
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
        }

        public boolean contains(Vec point) {
            double epsilon = 1e-9;
            return point.x >= minX - epsilon && point.x <= maxX + epsilon
                    && point.y >= minY - epsilon && point.y <= maxY + epsilon
                    && point.z >= minZ - epsilon && point.z <= maxZ + epsilon;
        }
    }

    public static final class Pose {
        private final Mode mode;
        private final Direction direction;
        private final int columnHeight;
        private final double deployProgress;
        private final double easedDeployProgress;
        private final double offsetY;
        private final double pivotX,pivotY,pivotZ,hingeDrop;
        private final double angleDegrees;
        private final double sine;
        private final double cosine;
        private final double levelOffsetX;
        private final double levelOffsetY;
        private final double levelOffsetZ;
        private final ArmHinge.Mode hingeMode;
        private final double[] splitHinge;

        private Pose(Mode mode, Direction direction, int height, double progress,double stowedFootY,double hingeDrop,double socketOffset,double activeAngle,double startAngle,boolean middleHinge) {
            this(mode,direction,height,progress,stowedFootY,hingeDrop,socketOffset,activeAngle,startAngle,middleHinge,middleHinge?ArmHinge.Mode.LEGACY_CENTER:ArmHinge.Mode.SINGLE,direction,1);
        }
        private Pose(Mode mode, Direction direction, int height, double progress,double stowedFootY,double hingeDrop,double socketOffset,double activeAngle,double startAngle,boolean middleHinge,ArmHinge.Mode hingeMode,Direction kink,int width) {
            // A diagonal hinge offset lowers the folded foot by twice the drop
            // while preserving its final horizontal reach and deployed pose.
            this.hingeDrop=hingeDrop;this.hingeMode=hingeMode;
            double lateral=middleHinge?MIDDLE_HINGE_OFFSET:hingeDrop;
            this.pivotX=PIVOT_X+direction.axisZ()*lateral;
            this.pivotY=middleHinge?middlePivotY(height,socketOffset):PIVOT_Y-hingeDrop;
            this.pivotZ=PIVOT_Z-direction.axisX()*lateral;
            this.mode = mode;
            this.direction = direction;
            this.columnHeight = height;
            this.deployProgress = progress;
            this.easedDeployProgress = smoothstep(progress);
            double stowed = 1.0 - easedDeployProgress;
            this.offsetY = mode == Mode.EXTEND ? (height + stowedFootY) * stowed : 0.0;
            this.angleDegrees = mode == Mode.ROTATE || mode == Mode.ROTATE_LEVEL ? startAngle+(activeAngle-startAngle)*stowed : 0.0;
            // Exact endpoints avoid tiny residual sideways translations in
            // fully deployed/stowed states and make joined faces coincide.
            this.splitHinge=hingeMode==ArmHinge.Mode.DOUBLE?new double[13]:null;
            if(splitHinge!=null){ArmHinge.prepareDouble(direction,kink,height,socketOffset,width,angleDegrees,splitHinge);this.sine=splitHinge[11];this.cosine=splitHinge[12];}
            else{this.sine = angleDegrees == 90.0 ? 1.0 : Math.sin(Math.toRadians(angleDegrees));this.cosine = angleDegrees == 90.0 ? 0.0 : Math.cos(Math.toRadians(angleDegrees));}
            if (mode == Mode.ROTATE_LEVEL) {
                double deployedAnkleY = -height + FOOT_SOCKET_Y + socketOffset;
                Vec swungAnkle = rotate(PIVOT_X, deployedAnkleY, PIVOT_Z);
                this.levelOffsetX = swungAnkle.x - PIVOT_X;
                this.levelOffsetY = swungAnkle.y - deployedAnkleY;
                this.levelOffsetZ = swungAnkle.z - PIVOT_Z;
            } else {
                this.levelOffsetX = 0.0;
                this.levelOffsetY = 0.0;
                this.levelOffsetZ = 0.0;
            }
        }

        public ArmHinge.Mode hingeMode(){return hingeMode;}
        /** The upper linkage follows the base half-angle only in Double mode. */
        public Vec transformUpperLinkVertex(double x,double y,double z){
            if(splitHinge!=null){double s=splitHinge[6],c=splitHinge[7],dot=direction.axisX()*x+direction.axisZ()*z,d=1-c;
                return new Vec(x*c-direction.axisZ()*y*s+direction.axisX()*dot*d+splitHinge[3],y*c+(direction.axisZ()*x-direction.axisX()*z)*s+splitHinge[4],z*c+direction.axisX()*y*s+direction.axisZ()*dot*d+splitHinge[5]);}
            return hingeMode==ArmHinge.Mode.LEGACY_CENTER?new Vec(x,y,z):rotate(x,y,z);
        }
        /** Second-derivative bound for a foot point, with respect to the full arm angle in radians. */
        public double footCurvatureBound(double x,double y,double z,double socketOffset){
            requireFinite(x,"x");requireFinite(y,"y");requireFinite(z,"z");requireFinite(socketOffset,"socketOffset");
            if(mode!=Mode.ROTATE&&mode!=Mode.ROTATE_LEVEL)return 0;
            if(mode==Mode.ROTATE_LEVEL){x=PIVOT_X;y=-columnHeight+FOOT_SOCKET_Y+socketOffset;z=PIVOT_Z;}
            if(splitHinge!=null)return ArmHinge.curvatureBound(direction,splitHinge,x,y,z);
            double radius=direction.axisX()!=0?Math.hypot(y-pivotY,z-pivotZ):Math.hypot(x-pivotX,y-pivotY);
            return radius+2*Math.abs(hingeDrop);
        }
        public Mode mode() { return mode; }
        public Direction direction() { return direction; }
        public int columnHeight() { return columnHeight; }
        public double deployProgress() { return deployProgress; }
        public double easedDeployProgress() { return easedDeployProgress; }
        /** Telescoping offset only; rotating modes keep deployed local coordinates. */
        public double footOffsetY() { return offsetY; }
        /** Local foot coordinate before the selected swinging transform. */
        public double footY() { return -columnHeight + offsetY; }
        /** Local arm/rod endpoint before the selected swinging transform. */
        public double rodBottomY() { return footY() + FOOT_SOCKET_Y; }
        public double rodTopY() { return ROD_TOP_Y; }
        public double angleDegrees() { return angleDegrees; }

        /**
         * Input includes each foot's integer block offset in the DEPLOYED
         * assembly. All feet use this one transform and keep their spacing.
         *
         * <p>ROTATE_LEVEL uses one shared ankle A=(.5,-height+5/16,.5).
         * The arm moves that ankle to A'=P+R(A-P). The lower swivel cancels
         * the arm's rotation for the ENTIRE connected foot group, giving
         * v'=A'+R^-1(R(v-A))=v+(A'-A). Consequently feet and their socket
         * receive only the same translation; their normals stay upright.
         * No member acquires its own pivot or an independent rotation.</p>
         */
        public Vec transformFootVertex(double x, double y, double z) {
            if (mode == Mode.EXTEND) return new Vec(x, y + offsetY, z);
            if (mode == Mode.ROTATE_LEVEL) {
                return new Vec(x + levelOffsetX, y + levelOffsetY, z + levelOffsetZ);
            }
            return rotate(x, y, z);
        }

        /** A wheel's top connector follows the arm angle while its tyre stays level. */
        public Vec transformConnectorVertex(double x,double y,double z,double cx,double cy,double cz){
            Vec at=transformFootVertex(cx,cy,cz),center=rotate(cx,cy,cz),point=rotate(x,y,z);
            if(mode==Mode.EXTEND||mode==Mode.STATIC)return transformFootVertex(x,y,z);
            return new Vec(at.x+point.x-center.x,at.y+point.y-center.y,at.z+point.z-center.z);
        }
        public Bounds transformConnectorBounds(Bounds b,double cx,double cy,double cz){
            double lx=Double.POSITIVE_INFINITY,ly=lx,lz=lx,hx=Double.NEGATIVE_INFINITY,hy=hx,hz=hx;
            for(int n=0;n<8;n++){Vec v=transformConnectorVertex((n&1)==0?b.minX:b.maxX,(n&2)==0?b.minY:b.maxY,(n&4)==0?b.minZ:b.maxZ,cx,cy,cz);lx=Math.min(lx,v.x);ly=Math.min(ly,v.y);lz=Math.min(lz,v.z);hx=Math.max(hx,v.x);hy=Math.max(hy,v.y);hz=Math.max(hz,v.z);}
            return new Bounds(lx,ly,lz,hx,hy,hz);
        }

        /**
         * Transform rigid moving rod/arm components about the upper endpoint
         * enclosed within the fixed housing. Both rotating modes use the
         * same arm transform. A ROTATE_LEVEL foot/socket must instead use
         * transformFootVertex() to stay upright at its lower swivel.
         * The mounting cap and outer sleeve remain stationary in every mode
         * and must never be passed through this transform.
         */
        public Vec transformRigidVertex(double x, double y, double z) {
            if (mode == Mode.EXTEND) return new Vec(x, y, z);
            return rotate(x, y, z);
        }

        /**
         * Optional endpoint-preserving transform for one telescoping rod
         * mesh. A renderer may instead draw a box between rodBottomY() and
         * rodTopY(), then apply transformRigidVertex().
         */
        public Vec transformRodVertex(double x, double deployedY, double z) {
            requireFinite(deployedY, "deployedY");
            if (mode != Mode.EXTEND) return rotate(x, deployedY, z);
            double deployedBottom = -columnHeight + FOOT_SOCKET_Y;
            double fractionFromTop = (ROD_TOP_Y - deployedY) / (ROD_TOP_Y - deployedBottom);
            double currentY = ROD_TOP_Y - fractionFromTop * (ROD_TOP_Y - rodBottomY());
            return new Vec(x, currentY, z);
        }

        public Bounds transformFootBounds(Bounds bounds) { return transformBounds(bounds, 1); }
        public Bounds transformRigidBounds(Bounds bounds) { return transformBounds(bounds, 0); }

        public Bounds transformUpperLinkBounds(Bounds bounds) { return transformBounds(bounds, 2); }

        private Bounds transformBounds(Bounds bounds, int kind) {
            if (bounds == null) throw new IllegalArgumentException("Bounds are missing.");
            double minX = Double.POSITIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double minZ = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            double maxZ = Double.NEGATIVE_INFINITY;
            for (int corner = 0; corner < 8; corner++) {
                double x = (corner & 1) == 0 ? bounds.minX : bounds.maxX;
                double y = (corner & 2) == 0 ? bounds.minY : bounds.maxY;
                double z = (corner & 4) == 0 ? bounds.minZ : bounds.maxZ;
                Vec transformed = kind==2?transformUpperLinkVertex(x,y,z):kind==1?transformFootVertex(x,y,z):transformRigidVertex(x,y,z);
                minX = Math.min(minX, transformed.x);
                minY = Math.min(minY, transformed.y);
                minZ = Math.min(minZ, transformed.z);
                maxX = Math.max(maxX, transformed.x);
                maxY = Math.max(maxY, transformed.y);
                maxZ = Math.max(maxZ, transformed.z);
            }
            return new Bounds(minX, minY, minZ, maxX, maxY, maxZ);
        }

        private Vec rotate(double x, double y, double z) {
            if(splitHinge!=null){double dot=direction.axisX()*x+direction.axisZ()*z,d=1-cosine;
                return new Vec(x*cosine-direction.axisZ()*y*sine+direction.axisX()*dot*d+splitHinge[0],y*cosine+(direction.axisZ()*x-direction.axisX()*z)*sine+splitHinge[1],z*cosine+direction.axisX()*y*sine+direction.axisZ()*dot*d+splitHinge[2]);}
            requireFinite(x, "x");
            requireFinite(y, "y");
            requireFinite(z, "z");
            double dx = x - pivotX;
            double dy = y - pivotY;
            double dz = z - pivotZ;
            // Rodrigues' rotation formula; the axis is one of +/-X or +/-Z.
            double ax = direction.axisX();
            double az = direction.axisZ();
            double dot = ax * dx + az * dz;
            double oneMinusCosine = 1.0 - cosine;
            return new Vec(pivotX + dx * cosine - az * dy * sine + ax * dot * oneMinusCosine,
                    pivotY + dy * cosine + (az * dx - ax * dz) * sine
                            + hingeDrop*sine*cosine,
                    pivotZ + dz * cosine + ax * dy * sine + az * dot * oneMinusCosine);
        }
    }

    /**
     * Raw deploy progress: 0 is stowed and 1 is fully deployed. This method
     * applies smoothstep ONCE. Do not ease progress again in the renderer.
     */
    public static Pose pose(Mode mode, Direction direction, int columnHeight,
                            double deployProgress) {
        return pose(mode,direction,columnHeight,deployProgress,RETRACTED_FOOT_Y);
    }
    public static Pose pose(Mode mode, Direction direction, int columnHeight,
                            double deployProgress,double stowedFootY) {
        return pose(mode,direction,columnHeight,deployProgress,stowedFootY,0);
    }
    public static Pose pose(Mode mode, Direction direction, int columnHeight,
                            double deployProgress,double stowedFootY,double hingeDrop) {
        return pose(mode,direction,columnHeight,deployProgress,stowedFootY,hingeDrop,0);
    }
    public static Pose pose(Mode mode,Direction direction,int columnHeight,double deployProgress,double stowedFootY,double hingeDrop,double socketOffset){
        requireFinite(socketOffset,"socketOffset");
        if(socketOffset<0||socketOffset>1)throw new IllegalArgumentException("Socket offset must fit within one block");
        requireFinite(hingeDrop,"hingeDrop");
        if(hingeDrop<0 || hingeDrop>3/16D)throw new IllegalArgumentException("Hinge drop must be between zero and three sixteenths of a block.");
        requireFinite(stowedFootY,"stowedFootY");
        if (mode == null || direction == null) {
            throw new IllegalArgumentException("Animation mode and direction are required.");
        }
        if (columnHeight < 1 || columnHeight > GearTopology.MAX_COLUMN_HEIGHT) {
            throw new IllegalArgumentException("Column height must be between 1 and 8.");
        }
        return pose(mode,direction,columnHeight,deployProgress,stowedFootY,hingeDrop,socketOffset,90);
    }

    /** Configurable active endpoint; the construction endpoint remains unchanged. */
    public static Pose pose(Mode mode,Direction direction,int height,double progress,double stowedFootY,double hingeDrop,double socketOffset,double activeAngle){
        return pose(mode,direction,height,progress,stowedFootY,hingeDrop,socketOffset,activeAngle,0);
    }

    public static Pose pose(Mode mode,Direction direction,int height,double progress,double stowedFootY,double hingeDrop,double socketOffset,double activeAngle,double startAngle){
        return pose(mode,direction,height,progress,stowedFootY,hingeDrop,socketOffset,activeAngle,startAngle,false);
    }
    public static Pose pose(Mode mode,Direction direction,int height,double progress,double stowedFootY,double hingeDrop,double socketOffset,double activeAngle,double startAngle,boolean middleHinge){
        requireFinite(startAngle,"startAngle");requireFinite(activeAngle,"activeAngle");
        if(startAngle < -180||startAngle > 180||activeAngle < -180||activeAngle > 180)throw new IllegalArgumentException("Arm endpoints must be within -180 to 180 degrees");
        if(height < 1||height > GearTopology.MAX_COLUMN_HEIGHT||mode==null||direction==null)throw new IllegalArgumentException("Invalid arm pose");
        requireFinite(stowedFootY,"stowedFootY");requireFinite(hingeDrop,"hingeDrop");requireFinite(socketOffset,"socketOffset");
        return new Pose(mode,direction,height,clampUnit(progress),stowedFootY,hingeDrop,socketOffset,activeAngle,startAngle,middleHinge);
    }

    /** New controls use typed hinge modes; the boolean overload retains old center-only snapshot semantics. */
    public static Pose pose(Mode mode,Direction direction,int height,double progress,double stowedFootY,double hingeDrop,double socketOffset,double activeAngle,double startAngle,ArmHinge.Mode hinge,Direction kink,int width){
        requireFinite(startAngle,"startAngle");requireFinite(activeAngle,"activeAngle");
        if(startAngle < -180||startAngle > 180||activeAngle < -180||activeAngle > 180)throw new IllegalArgumentException("Arm endpoints must be within -180 to 180 degrees");
        if(height < 1||height > GearTopology.MAX_COLUMN_HEIGHT||mode==null||direction==null||hinge==null||kink==null||width<1||width>2)throw new IllegalArgumentException("Invalid arm pose");
        requireFinite(stowedFootY,"stowedFootY");requireFinite(hingeDrop,"hingeDrop");requireFinite(socketOffset,"socketOffset");
        return new Pose(mode,direction,height,clampUnit(progress),stowedFootY,hingeDrop,socketOffset,activeAngle,startAngle,hinge==ArmHinge.Mode.LEGACY_CENTER,hinge,kink,width);
    }

    /** Arm Start is phase 1. Invert the pose easing so each level moves the same distance or angle. */
    public static double signalPhase(int level, boolean activateOnPower) {
        double travel = com.vandorlabs.ramp.RampLifecycle.signalTarget(true, false, activateOnPower, level, 0);
        if (travel == 0 || travel == 1) return 1 - travel;
        return phaseForPosition(1 - travel);
    }

    private static double phaseForPosition(double position) {
        return 0.5 + Math.sin(Math.asin(2 * clampUnit(position) - 1) / 3);
    }

    /** Ease in physical space. Pose construction will apply smoothstep to the returned phase. */
    public static final class AnalogStroke {
        private final double start, end, goal;
        private final int duration;
        private int tick;
        private double phase, proposed;

        public AnalogStroke(double current, double goal, int fullTicks) {
            this.goal = goal;
            phase = proposed = current;
            start = smoothstep(current);
            end = smoothstep(goal);
            // Square-root scaling keeps peak acceleration bounded on short strokes.
            duration = Math.max(8, (int)Math.ceil(fullTicks * Math.sqrt(Math.abs(end - start))));
        }

        public boolean matches(double current, double target) {
            return goal == target && (current == phase || current == proposed);
        }

        /** Advance only after the previous proposal passed collision and ownership checks. */
        public double next(double current) {
            if (current == goal) return goal;
            if (current != phase) {
                phase = current;
                tick++;
            }
            if (tick + 1 >= duration) return proposed = goal;
            double fraction = smoothstep((tick + 1) / (double)duration);
            proposed = phaseForPosition(start + (end - start) * fraction);
            if (goal > phase ? proposed <= phase || proposed >= goal : proposed >= phase || proposed <= goal)
                proposed = goal; // No representable intermediate phase remains.
            return proposed;
        }
    }

    /** Ease a raw position; finite overshoot is clamped to the end states. */
    public static double smoothstep(double progress) {
        double p = clampUnit(progress);
        return p * p * (3.0 - 2.0 * p);
    }

    /**
     * Advance the EXISTING raw progress toward its target. Changing target
     * does not reset the starting pose, so reversal does not cause a jump.
     * Duration is the time for a complete stroke, in the same units as delta.
     */
    public static double advance(double currentProgress, boolean deployedTarget,
                                  double deltaTicks, double durationTicks) {
        double current = clampUnit(currentProgress);
        requireFinite(deltaTicks, "deltaTicks");
        requireFinite(durationTicks, "durationTicks");
        if (deltaTicks < 0.0 || durationTicks <= 0.0) {
            throw new IllegalArgumentException("Delta must be nonnegative and duration must be positive.");
        }
        double step = deltaTicks / durationTicks;
        // Clamp before addition so huge but finite inputs cannot produce
        // an infinite intermediate progress.
        if (step >= 1.0 || Double.isInfinite(step)) return deployedTarget ? 1.0 : 0.0;
        return deployedTarget ? Math.min(1.0, current + step) : Math.max(0.0, current - step);
    }

    /** Interpolate adjacent raw tick values before building a pose. */
    public static double interpolate(double previous, double current, double partialTick) {
        double a = clampUnit(previous);
        double b = clampUnit(current);
        double t = clampUnit(partialTick);
        return a + (b - a) * t;
    }

    private static double clampUnit(double value) {
        requireFinite(value, "progress");
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static void requireFinite(double value, String name) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(name + " must be finite.");
        }
    }
}
