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

/**
 * A copy of {@link org.firstinspires.ftc.teamcode.subsystems.Launcher} with a different
 * flywheel speed controller. Only Robot uses it.
 * <p>
 * Launcher uses MotorEx's built-in velocity mode, which is feedforward + P only: its I term
 * is capped at 1 tick of summed error and MotorEx gives no way to raise the cap. With P alone
 * the flywheel settles below the target whenever the feedforward is a little short. This
 * version runs the motor in raw power mode and works out the power itself, using SolversLib's
 * PIDFController directly, so the I term can close that gap.
 * <p>
 * It is also a hybrid controller: when shots slow the flywheel well below the target, it gives
 * full power until the wheel is close again, instead of the small push PI would give.
 */
@Configurable
public class Launcher extends SubsystemBase {
    // Flywheel speeds are in encoder ticks per second (28 ticks per motor turn, so 1120 = 2400 RPM).
    public static double DEFAULT_SHOOT_VELOCITY = LauncherVelocity.POLLEN_HIVE.vel;
    // Full power tops out near 2500, so this leaves some power spare to recover after a shot.
    public static double MAX_SHOOT_VELOCITY = 2300;
    public static double SHOOT_VELOCITY_STEP = 10; // per Options + DPad Up/Down press

    // Flywheel gains in motor power (0 to 1), the units FeedforwardTuner measures. They are
    // used as they are: no conversion is needed because the motor runs in raw power mode.
    public static double FLYWHEEL_KS = 0.176040417; // power to overcome friction
    public static double FLYWHEEL_KV = 0.000328777; // power per tick/s of target speed
    public static double FLYWHEEL_KP = 0.001; // power per tick/s of error. TODO: Tune on the robot
    // Power per tick/s of error, for each second the error lasts. This closes the gap that P
    // leaves. TODO: Tune on the robot. Speed creeps up too slowly: double it. Speed hunts
    // around the target: halve it.
    public static double FLYWHEEL_KI = 0.001;
    // The most power the I term may add or remove. The I term also builds up while the wheel
    // spins up, so a bigger limit means more overshoot when it first reaches speed.
    public final double MAX_I_POWER = 0.1;
    // More than this many ticks/s below the target, the flywheel gets full power: the fastest
    // way back after shots or while spinning up. Keep it above the speed reading's jitter at a
    // steady speed (about 20 ticks/s on the graph), or full power will kick in by itself.
    // During a long burst the wheel tends to sit near the target minus this, unless KP is high
    // enough to hold it closer. TODO: Tune on the robot, with KP.
    public static double FULL_POWER_ERROR = 40;

    // The flywheel counts as at speed once it has stayed within AT_SPEED_TOLERANCE of the target
    // for AT_SPEED_TIME, so a wheel passing through the target on its way up doesn't count.
    // Shown as Launcher At Speed in telemetry, to tell the operator when to fire.
    public double AT_SPEED_TOLERANCE = 50; // ticks/s, about 4.5% of 1120
    public double AT_SPEED_TIME = 0.1; // seconds

    public double shootVel = DEFAULT_SHOOT_VELOCITY;
    // Remember what we commanded: reading power back from the hardware can be
    // slightly off (hub rounding), so exact comparisons on it are unreliable.
    private boolean running = false;
    // Same idea for the switcher. It isn't moved until first commanded, so this
    // starts as an assumption.
    private SwitcherPosition switcherPosition = SwitcherPosition.POLLEN;
    private final MotorEx flywheel;
    // Its gains are set again every loop from the FLYWHEEL_ fields; see applyPidGains()
    private final PIDFController flywheelPid = new PIDFController(FLYWHEEL_KP, FLYWHEEL_KI, 0, 0);
    // How long the flywheel has been within AT_SPEED_TOLERANCE; see periodic()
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
        // pollen = 0, nectar = 1

        //this.camera = new LogitechCamera(hardwareMap, camera);
    }

    /**
     * Holds the flywheel at the shooting speed. It has to run every loop;
     * CommandScheduler.run() calls it for us.
     * <p>
     * More than FULL_POWER_ERROR below the target, the flywheel gets full power, and the I term
     * is kept at zero so it can't build up and then push the wheel past the target. Otherwise:
     * <pre>
     * power = KS + KV * target                 (feedforward: the power we expect to need)
     *       + KP * error + KI * summed error   (PI: corrects whatever is left over)
     * </pre>
     * where error = target speed - measured speed. The gains are read every loop, so changes
     * made in Panels take effect straight away.
     * It also works out whether the flywheel is at speed, for {@link #isAtSpeed()}.
     */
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
        // Never below 0: negative power would drive the flywheel backward to slow it down.
        flywheel.set(Math.max(0, Math.min(1, power)));

        boolean nowInTolerance = Math.abs(shootVel - velocity) <= AT_SPEED_TOLERANCE;
        if (nowInTolerance && !inTolerance) inToleranceTimer.reset();
        inTolerance = nowInTolerance;
        atSpeed = inTolerance && inToleranceTimer.seconds() >= AT_SPEED_TIME;
    }

    /** Copies the FLYWHEEL_ gains into the PI controller, so changes made in Panels are used. */
    private void applyPidGains() {
        flywheelPid.setPIDF(FLYWHEEL_KP, FLYWHEEL_KI, 0, 0);
        // The controller limits the summed error (in ticks), not the I power, so convert.
        // Its default limit of 1 is far too small to be useful here.
        if (FLYWHEEL_KI > 0) {
            double integralLimit = MAX_I_POWER / FLYWHEEL_KI;
            flywheelPid.integrationControl.setIntegrationBounds(-integralLimit, integralLimit);
        }
    }

    /**
     * Whether the flywheel is running and has settled at the target speed. A shot slows the
     * flywheel, so this goes false again after each one until the wheel recovers.
     */
    public boolean isAtSpeed() {
        return atSpeed;
    }

    /** Starts the flywheel. {@link #periodic()} then holds it at the shooting speed. */
    public void startLauncher() {
        // Start with a clean I term and timer, but leave them alone if the flywheel is already
        // running: clearing the I term then would make the speed sag until it built back up.
        if (!running) flywheelPid.reset();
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

    /** The speed the flywheel is held at while the launcher is on, in ticks/s. */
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
