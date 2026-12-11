package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.motors.Motor;
import com.seattlesolvers.solverslib.hardware.motors.MotorEx;
import com.seattlesolvers.solverslib.hardware.servos.ServoEx;

import org.firstinspires.ftc.teamcode.hardware.LogitechCamera;
import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;

public class Launcher extends SubsystemBase {
    // Flywheel speeds are in encoder ticks per second (28 ticks per motor turn, so 1120 = 2400 RPM).
    // TODO: Measure the flower and hive speeds. As raw power they were ~0.18 = flower, ~0.5 = hive.
    private static final double DEFAULT_SHOOT_VELOCITY = 1120;
    // Full power tops out near 2500, so this leaves some power spare to recover after a shot.
    private static final double MAX_SHOOT_VELOCITY = 2300;
    private static final double SHOOT_VELOCITY_STEP = 10; // per Options + DPad Up/Down press

    // Flywheel gains in motor power (0 to 1), the units FeedforwardTuner measures.
    // The constructor converts them to the units SolversLib wants.
    private static final double FLYWHEEL_KP = 0.001; // power per tick/s of error. TODO: Tune on the robot
    private static final double FLYWHEEL_KS = 0.176040417; // power to overcome friction
    private static final double FLYWHEEL_KV = 0.000328777; // power per tick/s of target speed

    private double shootVel = DEFAULT_SHOOT_VELOCITY;
    // Remember what we commanded: reading power back from the hardware can be
    // slightly off (hub rounding), so exact comparisons on it are unreliable.
    private boolean running = false;
    // Same idea for the switcher. It isn't moved until first commanded, so this
    // starts as an assumption.
    private SwitcherPosition switcherPosition;
    private final MotorEx flywheel;
    private final ServoEx turret;
    private final ServoEx switcher;
//    private final LogitechCamera camera;

    public enum SwitcherPosition {
        POLLEN(0.25),
        NECTAR(0.85);

        final double pos;

        SwitcherPosition(double pos) {
            this.pos = pos;
        }
    }

    public Launcher(HardwareMap hardwareMap, String flywheel, String turret, String switcher, String camera) {
        this.flywheel = new MotorEx(hardwareMap, flywheel, Motor.GoBILDA.BARE); // TODO: add customCPR (28?) and customRPM (6000?)
        this.flywheel.setZeroPowerBehavior(Motor.ZeroPowerBehavior.FLOAT);
        this.flywheel.setInverted(false);
        this.flywheel.setRunMode(Motor.RunMode.VelocityControl);

        // SolversLib divides the PID + feedforward total by the motor's max ticks/s to get
        // power (see MotorEx.set), so gains measured in power must be multiplied by it here.
        double maxVelocity = this.flywheel.ACHIEVABLE_MAX_TICKS_PER_SECOND;
        this.flywheel.setVeloCoefficients(FLYWHEEL_KP * maxVelocity, 0, 0);
        this.flywheel.setFeedforwardCoefficients(FLYWHEEL_KS * maxVelocity, FLYWHEEL_KV * maxVelocity);
        this.flywheel.setBuffer(1.0); // the default of 0.9 would cut every target speed by 10%

        // -45 to 30 degrees (possible total 80-86)
        this.turret = new ServoEx(hardwareMap, turret, 0, 86); // TODO: Test and ensure range
        this.turret.setInverted(false);

        this.switcher = new ServoEx(hardwareMap, switcher, 0.8);
        this.switcher.setInverted(false);
        // pollen = 0, nectar = 1

        //this.camera = new LogitechCamera(hardwareMap, camera);
    }

    /**
     * Runs the flywheel's velocity control. SolversLib only recalculates power when it is
     * called, so this has to happen every loop. CommandScheduler.run() calls it for us.
     */
    @Override
    public void periodic() {
        if (running) flywheel.setVelocity(shootVel);
    }

    /** Starts the flywheel. {@link #periodic()} then holds it at the shooting speed. */
    public void startLauncher() {
        flywheel.setRunMode(Motor.RunMode.VelocityControl);
        running = true;
    }

    public void increaseShootVel() {
        adjustShootVel(SHOOT_VELOCITY_STEP);
    }

    public void decreaseShootVel() {
        adjustShootVel(-SHOOT_VELOCITY_STEP);
    }

    /**
     * Changes the flywheel's target speed by {@code delta} ticks/s, clamped to
     * [0, MAX_SHOOT_VELOCITY]. If the flywheel is running, {@link #periodic()} picks it up.
     */
    private void adjustShootVel(double delta) {
        shootVel = Math.max(0, Math.min(MAX_SHOOT_VELOCITY, shootVel + delta));
    }

    /** Cuts power and lets the flywheel coast down. */
    public void stopLauncher() {
        running = false;
        // Not setVelocity(0): velocity control would drive the flywheel backward to brake it.
        flywheel.setRunMode(Motor.RunMode.RawPower);
        flywheel.set(0);
    }

    public boolean isRunning() {
        return running;
    }

    public void setPosition(SwitcherPosition position) {
        this.switcher.set(position.pos);
        this.switcherPosition = position;
    }

    public AprilTagClusterDetection getCluster() {
        // Get closest cluster that pertains to our alliance
//        return camera.getDetections().stream()
//                .map(d -> (AprilTagClusterDetection) d)
//                .filter(c -> !c.metadata.name.contains(ALLIANCE)) // In alliance
//                .min(Comparator.comparingDouble(c -> c.ftcPose.y)) // Closest
//                .orElse(null);

        return null;
    }

    public void resetTurret() {
        turret.set(38);
    }

    public void aim(AprilTagClusterDetection cluster) {
        // Minimize bearing
        double bearing = cluster.ftcPose.bearing; // Positive - left, Negative - right
        turret.set(turret.get() - bearing);
    }

    public double getPower() {
        return flywheel.getRawPower();
    }

    public double getTargetVelocity() {
        return shootVel;
    }

    public double getVelocity() {
        return flywheel.getVelocity();
    }

    public double getAngle() {
        return turret.get();
    }

    public double getClusterAngle() {
        AprilTagClusterDetection cluster = getCluster();
        return (cluster != null) ? cluster.ftcPose.bearing : Double.NaN;
    }

    public SwitcherPosition getSwitcherPosition() {
        return switcherPosition;
    }
}
