package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.motors.Motor;
import com.seattlesolvers.solverslib.hardware.motors.MotorEx;
import com.seattlesolvers.solverslib.hardware.servos.ServoEx;

import org.firstinspires.ftc.teamcode.hardware.LogitechCamera;
import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;

public class Launcher extends SubsystemBase {
    private static final double DEFAULT_SHOOT_VELOCITY = 1120; // ~0.18 = flower, ~0.5 = hive
    private static final double MIN_SHOOT_POWER = 0.0;
    private static final double MAX_SHOOT_POWER = 1.0;
    private static final double SHOOT_VELOCITY_STEP = 10; // per Options + DPad Up/Down press

    private double shootVel = DEFAULT_SHOOT_VELOCITY;
    // Remember what we commanded: reading power back from the hardware can be
    // slightly off (hub rounding), so exact comparisons on it are unreliable.
    private boolean running = false;
    // Same idea for the switcher. It isn't moved until first commanded, so this
    // starts as an assumption.
    private SwitcherPosition switcherPosition = SwitcherPosition.POLLEN;
    private final MotorEx flywheel;
    private final ServoEx turret;
    private final ServoEx switcher;
//    private final LogitechCamera camera;

    public enum SwitcherPosition {
        POLLEN(0.25),
        NECTAR(0.8);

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

        this.flywheel.setVeloCoefficients(0.00025, 0, 0);
        this.flywheel.setFeedforwardCoefficients(0.176040417, 0.000328777);

        // -45 to 30 degrees (possible total 80-86)
        this.turret = new ServoEx(hardwareMap, turret, 0, 86); // TODO: Test and ensure range
        this.turret.setInverted(false);

        this.switcher = new ServoEx(hardwareMap, switcher, 0.8);
        this.switcher.setInverted(false);
        // pollen = 0, nectar = 1

        //this.camera = new LogitechCamera(hardwareMap, camera);
    }

    public void startLauncher() {
        this.flywheel.set(shootVel);
        running = true;
    }

    public void increaseShootVel() {
        adjustShootVel(SHOOT_VELOCITY_STEP);
    }

    public void decreaseShootVel() {
        adjustShootVel(-SHOOT_VELOCITY_STEP);
    }

    /**
     * Changes the flywheel's shooting power by {@code delta}, clamped to [0, 1].
     * If the flywheel is running, the new power is sent to the motor right away.
     */
    private void adjustShootVel(double delta) {
        // double newPower = Math.max(MIN_SHOOT_POWER, Math.min(MAX_SHOOT_POWER, shootPower + delta));
        // Round to 4 decimals so repeated steps don't drift (e.g. 0.30000000000000004)
        // shootVel = Math.round(newPower * 10000) / 10000.0;
        if (running) {
            flywheel.set(shootVel);
        }
    }

    // public double getShootPower() {
        // return shootPower;
    // }

    public void stopLauncher() {
        this.flywheel.setVelocity(0);
        running = false;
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
