package org.firstinspires.ftc.teamcode.opmodes;

import com.bylazar.telemetry.JoinedTelemetry;
import com.bylazar.telemetry.PanelsTelemetry;
import com.bylazar.telemetry.TelemetryManager;
import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.util.ElapsedTime;
import com.seattlesolvers.solverslib.command.CommandScheduler;
import com.seattlesolvers.solverslib.command.ConditionalCommand;
import com.seattlesolvers.solverslib.command.DeferredCommand;
import com.seattlesolvers.solverslib.command.InstantCommand;
import com.seattlesolvers.solverslib.command.SequentialCommandGroup;
import com.seattlesolvers.solverslib.command.button.Trigger;
import com.seattlesolvers.solverslib.gamepad.GamepadEx;
import com.seattlesolvers.solverslib.gamepad.GamepadKeys;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Robot;
import org.firstinspires.ftc.teamcode.subsystems.Drivetrain;
import org.firstinspires.ftc.teamcode.subsystems.Feeder;
import org.firstinspires.ftc.teamcode.subsystems.Intake;
import org.firstinspires.ftc.teamcode.subsystems.Launcher;
import org.firstinspires.ftc.teamcode.subsystems.Lifter;
import org.firstinspires.ftc.teamcode.subsystems.Transfer;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * A copy of {@link org.firstinspires.ftc.teamcode.opmodes.TwoController} that drives a
 * {@link Robot}, so the flywheel is controlled by {@link Launcher}. The button
 * bindings are the same.
 * <p>
 * Telemetry also goes to Panels, often enough to graph the flywheel speed through a burst
 * of shots. The Driver Station only updates every 250 ms, too slowly to show the dips.
 */
@TeleOp(name = "Two Controller TeleOp (PID)")
public class TwoController extends OpMode {
    // How often Panels is sent telemetry, in ms. Panels' default of 75 ms gives only about 3
    // points between shots 250 ms apart. Faster than the loop makes no difference.
    private static final long PANELS_UPDATE_INTERVAL_MS = 20;

    // Driver Station and Panels together. Use this, not the OpMode's own telemetry.
    private Telemetry allTelemetry;
    private TelemetryManager panels;
    // Panels' update interval when this OpMode started, put back in stop() so other OpModes
    // aren't affected. The setting lasts until the Robot Controller app restarts.
    private long previousPanelsUpdateInterval;
    private final ElapsedTime loopTimer = new ElapsedTime();
    private List<LynxModule> hubs;
    private Robot robot;
    private GamepadEx driver1;
    private GamepadEx driver2;
    private Drivetrain.DriveState driveState;
    private double driveLimiter;
    private double fastLimit;
    private double slowLimit;

    @Override
    public void init() {
        // Bulk reads: one read per hub per loop returns all encoder, velocity,
        // digital, and analog values. MANUAL means the values stay cached until
        // clearBulkCache() is called at the top of loop().
        hubs = hardwareMap.getAll(LynxModule.class);
        for (LynxModule hub : hubs) {
            hub.setBulkCachingMode(LynxModule.BulkCachingMode.MANUAL);
        }

        panels = PanelsTelemetry.INSTANCE.getTelemetry();
        previousPanelsUpdateInterval = panels.getUpdateInterval();
        panels.setUpdateInterval(PANELS_UPDATE_INTERVAL_MS);
        allTelemetry = new JoinedTelemetry(PanelsTelemetry.INSTANCE.getFtcTelemetry(), telemetry);

        robot = new Robot(hardwareMap, allTelemetry);
        driver1 = new GamepadEx(gamepad1);
        driver2 = new GamepadEx(gamepad2);

        driveState = Drivetrain.DriveState.ROBOT_CENTRIC;
        fastLimit = 1.0;
        slowLimit = 0.6;
        driveLimiter = fastLimit;

        // Drive State Button
        driver1.getGamepadButton(GamepadKeys.Button.TOUCHPAD)
                .whenPressed(new ConditionalCommand(
                        new InstantCommand(() -> driveState = Drivetrain.DriveState.ROBOT_CENTRIC),
                        new InstantCommand(() -> driveState = Drivetrain.DriveState.FIELD_CENTRIC),
                        () -> (driveState == Drivetrain.DriveState.FIELD_CENTRIC)
                ));

        // Drive Slow: Left Trigger (While Held)
        new Trigger(triggerPressed(driver1, GamepadKeys.Trigger.LEFT_TRIGGER))
                .whenActive(new InstantCommand(() -> driveLimiter = slowLimit))
                .whenInactive(new InstantCommand(() -> driveLimiter = fastLimit));

        // Intake Start/Stop Button
        driver1.getGamepadButton(GamepadKeys.Button.RIGHT_BUMPER)
                .whenPressed(new ConditionalCommand(
                        robot.stopIntake(),
                        new SequentialCommandGroup(robot.startIntake(), robot.startTransfer()),
                        () -> (robot.getIntakeState() == Intake.IntakeState.ON)
                ));

        // Intake Eject Start/Stop Button
        driver1.getGamepadButton(GamepadKeys.Button.LEFT_BUMPER)
                .whenPressed(new ConditionalCommand(
                        robot.stopIntake(),
                        new SequentialCommandGroup(robot.ejectIntake(), robot.ejectTransfer()),
                        () -> (robot.getIntakeState() == Intake.IntakeState.REVERSE)
                ));

        // Feeder Eject Start/Stop Button
        driver2.getGamepadButton(GamepadKeys.Button.TRIANGLE)
                .whenPressed(new ConditionalCommand(
                        robot.stopFeeder(),
                        robot.ejectFeeder(),
                        () -> (robot.getFeederState() == Feeder.FeederState.REVERSE)
                ));

        // DPad Up/Down: alone they run mechanisms only while held (whenHeld cancels
        // the command on release, which puts things back the way they were); with
        // Options held they change launcher speed by 0.01 instead. Options is checked
        // once, when the DPad is pressed, so releasing the buttons in either order
        // does nothing extra.
        BooleanSupplier optionsHeld = () -> driver2.getButton(GamepadKeys.Button.OPTIONS);

        // DPad Up: Launcher Speed + (with Options) / Intake + Transfer + Flywheel while held
        driver2.getGamepadButton(GamepadKeys.Button.DPAD_UP)
                .whenHeld(new ConditionalCommand(
                        robot.increaseLauncherSpeed(),
                        robot.loadAndSpinUp(),
                        optionsHeld
                ));

        // DPad Down: Launcher Speed - (with Options) / Transfer + Intake + Feeder Eject while held
        driver2.getGamepadButton(GamepadKeys.Button.DPAD_DOWN)
                .whenHeld(new ConditionalCommand(
                        robot.decreaseLauncherSpeed(),
                        robot.ejectAll(),
                        optionsHeld
                ));

        // Feeder runs while Right Trigger is held. It doesn't wait for the flywheel: the
        // operator can fire at any time, using Launcher At Speed in telemetry as a guide.
        new Trigger(triggerPressed(driver2, GamepadKeys.Trigger.RIGHT_TRIGGER))
                .whenActive(robot.startFeeder())
                .whenInactive(robot.stopFeeder());


        // Launcher Start/Stop Button
        driver2.getGamepadButton(GamepadKeys.Button.RIGHT_BUMPER)
                .whenPressed(new ConditionalCommand(
                        robot.stopLauncher(),
                        robot.startLauncher(),
                        () -> (robot.isLauncherActive())
                ));

        BooleanSupplier LBHeld = () -> driver2.getButton(GamepadKeys.Button.LEFT_BUMPER);

        driver1.getGamepadButton(GamepadKeys.Button.DPAD_UP)
                .whenPressed(new ConditionalCommand(
                        new DeferredCommand(robot::raiseLifter, null),
                        new DeferredCommand(robot::lowerLifter, null),
                        () -> (robot.isLifterDown())
                ));

        driver1.getGamepadButton(GamepadKeys.Button.DPAD_LEFT)
                .whenPressed(new ConditionalCommand(
                        robot.closeGate(),
                        robot.openGate(),
                        () -> (robot.getGatePosition() == Lifter.GatePosition.OPEN)
                ));

        // Switcher Position Toggle (with Left Bumper Held) / Lifter Raise/Lower Button
        driver2.getGamepadButton(GamepadKeys.Button.SQUARE)
                .whenPressed(new ConditionalCommand(
                        new ConditionalCommand(
                                robot.setSwitcher(Launcher.SwitcherPosition.POLLEN),
                                robot.setSwitcher(Launcher.SwitcherPosition.NECTAR),
                                () -> (robot.getSwitcherPosition() == Launcher.SwitcherPosition.NECTAR)
                        ),
                        new ConditionalCommand(
                                new DeferredCommand(robot::raiseLifter, null),
                                new DeferredCommand(robot::lowerLifter, null),
                                () -> (robot.isLifterDown())
                        ),
                        LBHeld
                ));

        // Gate Open/Close Button (with Left Bumper Held) / Transfer Start/Stop Button
        driver2.getGamepadButton(GamepadKeys.Button.CROSS)
                .whenPressed(new ConditionalCommand(
                        new ConditionalCommand(
                                robot.closeGate(),
                                robot.openGate(),
                                () -> (robot.getGatePosition() == Lifter.GatePosition.OPEN)
                        ),
                        new ConditionalCommand(
                                robot.stopTransfer(),
                                robot.startTransfer(),
                                () -> (robot.getTransferState() == Transfer.TransferState.ON)
                        ),
                        LBHeld
                ));

        // Change Between Velocities (with Left Bumper Held) / Transfer Eject Start/Stop Button
        driver2.getGamepadButton(GamepadKeys.Button.CIRCLE)
                .whenPressed(new ConditionalCommand(
                        new ConditionalCommand(
                                robot.setLauncherVelocity(Launcher.LauncherVelocity.NECTAR_FLOWER),
                                robot.setLauncherVelocity(Launcher.LauncherVelocity.NECTAR_HIVE),
                                () -> (true)
                        ),
                        new ConditionalCommand(
                                robot.stopTransfer(),
                                robot.ejectTransfer(),
                                () -> (robot.getTransferState() == Transfer.TransferState.REVERSE)
                        ),
                        LBHeld
                ));

        new Trigger()
                .whenActive(new InstantCommand(() -> gamepad2.rumble(1000)));

        // Telemetry
        allTelemetry.addData("Status", "Initialized");
        allTelemetry.addData("Drive Mode", driveState);
        allTelemetry.update();
    }

    @Override
    public void start() {
        // So the first Loop Time doesn't include the time spent waiting in init
        loopTimer.reset();

        // Initialize turret + stinger
        CommandScheduler.getInstance().schedule(robot.resetTurret());
        CommandScheduler.getInstance().schedule(robot.setSwitcher(Launcher.SwitcherPosition.POLLEN));

        CommandScheduler.getInstance().schedule(robot.downGate());
        CommandScheduler.getInstance().schedule(robot.lowerStarter());
    }

    // Analog trigger thresholds: counts as pressed above PRESS, and only counts as
    // released again below RELEASE, so a half-squeezed trigger hovering near one
    // value can't make the mechanism flicker on and off.
    private static final double TRIGGER_PRESS = 0.5;
    private static final double TRIGGER_RELEASE = 0.2;

    private static BooleanSupplier triggerPressed(final GamepadEx gamepad, final GamepadKeys.Trigger trigger) {
        return new BooleanSupplier() {
            private boolean pressed = false;

            @Override
            public boolean getAsBoolean() {
                double value = gamepad.getTrigger(trigger);
                if (value > TRIGGER_PRESS) pressed = true;
                else if (value < TRIGGER_RELEASE) pressed = false;
                return pressed;
            }
        };
    }

    @Override
    public void loop() {
        // Must run first: drop last loop's cached values so this loop reads fresh ones
        for (LynxModule hub : hubs) {
            hub.clearBulkCache();
        }

        CommandScheduler.getInstance().run();
        driver1.readButtons();
        driver2.readButtons();

        robot.drive(driveState, driver1, driveLimiter);

        // Time since the last loop started, which is how often the flywheel control runs
        allTelemetry.addData("Loop Time (ms)", loopTimer.milliseconds());
        loopTimer.reset();
        allTelemetry.addData("Alliance", TransferData.ALLIANCE);
        allTelemetry.addData("Drive Mode", driveState);
        allTelemetry.addData("Drive Limiter", driveLimiter);
        robot.getTelemetry();
        allTelemetry.update();
    }

    @Override
    public void stop() {
        // Reset Command Scheduler
        CommandScheduler.getInstance().reset();
        if (panels != null) panels.setUpdateInterval(previousPanelsUpdateInterval);
    }

}
