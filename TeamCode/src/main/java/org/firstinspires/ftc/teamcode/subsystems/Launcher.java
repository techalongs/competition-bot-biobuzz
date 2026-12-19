package org.firstinspires.ftc.teamcode.subsystems;

import com.bylazar.configurables.annotations.Configurable;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.util.ElapsedTime;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.controller.PIDFController;
import com.seattlesolvers.solverslib.hardware.motors.Motor;
import com.seattlesolvers.solverslib.hardware.motors.MotorEx;
import com.seattlesolvers.solverslib.hardware.servos.ServoEx;

import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;

@Configurable
public class Launcher extends SubsystemBase {
    // Speeds are in encoder ticks per second (28 ticks per motor turn)
    public static double DEFAULT_SHOOT_VELOCITY = LauncherVelocity.POLLEN_HIVE.vel;
    public static double MAX_SHOOT_VELOCITY = 2300;
    public static double SHOOT_VELOCITY_STEP = 10; // per Options + DPad Up/Down press

    // Gains are in motor power (0 to 1). See doc/flywheel-tuning.md
    public static double FLYWHEEL_KS = 0.176040417; // power to overcome friction
    public static double FLYWHEEL_KV = 0.000328777; // power per tick/s of target speed
    public static double FLYWHEEL_KP = 0.001; // power per tick/s of error
    public static double FLYWHEEL_KI = 0.001; // power per tick/s of error, per second
    public final double MAX_I_POWER = 0.1;
    // Keep above the speed reading's jitter (about 20 ticks/s), or full power kicks in by itself
    public static double FULL_POWER_ERROR = 40;

    public double AT_SPEED_TOLERANCE = 50; // ticks/s
    public double AT_SPEED_TIME = 0.1; // seconds

    public double shootVel = DEFAULT_SHOOT_VELOCITY;
    // Commanded state, because power read back from the hub can be slightly off
    private boolean running = false;
    // Assumed until the switcher is first commanded
    private SwitcherPosition switcherPosition = SwitcherPosition.POLLEN;
    private final MotorEx flywheel;
    private final PIDFController flywheelPid = new PIDFController(FLYWHEEL_KP, FLYWHEEL_KI, 0, 0);
    private final ElapsedTime inToleranceTimer = new ElapsedTime();
    private boolean inTolerance = false;
    private boolean atSpeed = false;
    private final ServoEx turret;
    private final ServoEx switcher;
//    private final LogitechCamera camera;

    public enum LauncherVelocity {
        POLLEN_HIVE(1120),
        NECTAR_HIVE(1500),
        POLLEN_FLOWER(500),
        NECTAR_FLOWER(700);

        public final double vel;

        LauncherVelocity(double vel) {
            this.vel = vel;
        }
    }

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
        // RawPower: periodic() decides the power, not MotorEx's velocity mode
        this.flywheel.setRunMode(Motor.RunMode.RawPower);
        applyPidGains();

        // -45 to 30 degrees (possible total 80-86)
        this.turret = new ServoEx(hardwareMap, turret, 0, 86); // TODO: Test and ensure range
        this.turret.setInverted(false);

        this.switcher = new ServoEx(hardwareMap, switcher, 0.8);
        this.switcher.setInverted(false);

        //this.camera = new LogitechCamera(hardwareMap, camera);
    }

    @Override
    public void periodic() {
        if (!running) return;

        double velocity = flywheel.getVelocity();
        double error = shootVel - velocity;
        double power;
        if (error > FULL_POWER_ERROR) {
            power = 1;
            flywheelPid.reset();
        } else {
            applyPidGains();
            double feedforward = shootVel > 0 ? FLYWHEEL_KS + FLYWHEEL_KV * shootVel : 0;
            power = feedforward + flywheelPid.calculate(velocity, shootVel);
        }
        // Negative power would drive the flywheel backward
        flywheel.set(Math.max(0, Math.min(1, power)));

        boolean nowInTolerance = Math.abs(shootVel - velocity) <= AT_SPEED_TOLERANCE;
        if (nowInTolerance && !inTolerance) inToleranceTimer.reset();
        inTolerance = nowInTolerance;
        atSpeed = inTolerance && inToleranceTimer.seconds() >= AT_SPEED_TIME;
    }

    private void applyPidGains() {
        flywheelPid.setPIDF(FLYWHEEL_KP, FLYWHEEL_KI, 0, 0);
        // The controller limits the summed error (in ticks), not the I power, so convert
        if (FLYWHEEL_KI > 0) {
            double integralLimit = MAX_I_POWER / FLYWHEEL_KI;
            flywheelPid.integrationControl.setIntegrationBounds(-integralLimit, integralLimit);
        }
    }

    public boolean isAtSpeed() {
        return atSpeed;
    }

    public void startLauncher() {
        // Resetting while already running would make the speed sag
        if (!running) flywheelPid.reset();
        running = true;
    }

    public void increaseShootVel() {
        adjustShootVel(SHOOT_VELOCITY_STEP);
    }

    public void decreaseShootVel() {
        adjustShootVel(-SHOOT_VELOCITY_STEP);
    }

    private void adjustShootVel(double delta) {
        shootVel = Math.max(0, Math.min(MAX_SHOOT_VELOCITY, shootVel + delta));
    }

    public void stopLauncher() {
        running = false;
        inTolerance = false;
        atSpeed = false;
        flywheel.set(0);
    }

    public void setVelocity(LauncherVelocity velocity) {
        shootVel = velocity.vel;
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

    public double getTargetVelocity() {
        return shootVel;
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
