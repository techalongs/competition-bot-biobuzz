package org.firstinspires.ftc.teamcode.subsystems.pid;

import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.seattlesolvers.solverslib.command.CommandScheduler;
import com.seattlesolvers.solverslib.command.ConditionalCommand;
import com.seattlesolvers.solverslib.command.InstantCommand;
import com.seattlesolvers.solverslib.command.SequentialCommandGroup;
import com.seattlesolvers.solverslib.command.button.Trigger;
import com.seattlesolvers.solverslib.gamepad.GamepadEx;
import com.seattlesolvers.solverslib.gamepad.GamepadKeys;

import org.firstinspires.ftc.teamcode.opmodes.TransferData;
import org.firstinspires.ftc.teamcode.subsystems.Drivetrain;
import org.firstinspires.ftc.teamcode.subsystems.Feeder;
import org.firstinspires.ftc.teamcode.subsystems.Intake;
import org.firstinspires.ftc.teamcode.subsystems.Lifter;
import org.firstinspires.ftc.teamcode.subsystems.Transfer;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * A copy of {@link org.firstinspires.ftc.teamcode.opmodes.TwoController} that drives a
 * {@link PIDRobot}, so the flywheel is controlled by {@link PIDLauncher}. The button
 * bindings are the same.
 */
@TeleOp(name = "Two Controller TeleOp (PID)")
public class PIDTwoController extends OpMode {
    private List<LynxModule> hubs;
    private PIDRobot robot;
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

        robot = new PIDRobot(hardwareMap, telemetry);
        driver1 = new GamepadEx(gamepad1);
        driver2 = new GamepadEx(gamepad2);

        driveState = Drivetrain.DriveState.ROBOT_CENTRIC;
        fastLimit = 1.0;
        slowLimit = 0.6;
        driveLimiter = fastLimit;

        // Initialize turret
        CommandScheduler.getInstance().schedule(robot.resetTurret());
        CommandScheduler.getInstance().schedule(robot.setSwitcher(PIDLauncher.SwitcherPosition.POLLEN));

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

        // Transfer Eject Start/Stop Button
        driver2.getGamepadButton(GamepadKeys.Button.CIRCLE)
                .whenPressed(new ConditionalCommand(
                        robot.stopTransfer(),
                        robot.ejectTransfer(),
                        () -> (robot.getTransferState() == Transfer.TransferState.REVERSE)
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

        // Feeder runs while Right Trigger is held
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

        // Switcher Position Toggle (with Left Bumper Held) / Lifter Raise/Lower Button
        driver2.getGamepadButton(GamepadKeys.Button.SQUARE)
                .whenPressed(new ConditionalCommand(
                        new ConditionalCommand(
                                robot.setSwitcher(PIDLauncher.SwitcherPosition.POLLEN),
                                robot.setSwitcher(PIDLauncher.SwitcherPosition.NECTAR),
                                () -> (robot.getSwitcherPosition() == PIDLauncher.SwitcherPosition.NECTAR)
                        ),
                        new ConditionalCommand(
                                robot.raiseLifter(),
                                robot.lowerLifter(),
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

        // Telemetry
        telemetry.addData("Status", "Initialized");
        telemetry.addData("Drive Mode", driveState);
        telemetry.update();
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

        telemetry.addData("Alliance", TransferData.ALLIANCE);
        telemetry.addData("Drive Mode", driveState);
        telemetry.addData("Drive Limiter", driveLimiter);
        robot.getTelemetry();
        telemetry.update();
    }

    @Override
    public void stop() {
        // Reset Command Scheduler
        CommandScheduler.getInstance().reset();
    }

}
