package org.firstinspires.ftc.teamcode.opmodes;

import com.qualcomm.robotcore.eventloop.opmode.Disabled;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.seattlesolvers.solverslib.command.CommandScheduler;
import com.seattlesolvers.solverslib.command.ConditionalCommand;
import com.seattlesolvers.solverslib.command.InstantCommand;
import com.seattlesolvers.solverslib.gamepad.GamepadEx;
import com.seattlesolvers.solverslib.gamepad.GamepadKeys;

import org.firstinspires.ftc.teamcode.subsystems.Drivetrain;
import org.firstinspires.ftc.teamcode.Robot;
import org.firstinspires.ftc.teamcode.subsystems.Feeder;
import org.firstinspires.ftc.teamcode.subsystems.Intake;
import org.firstinspires.ftc.teamcode.subsystems.Launcher;
import org.firstinspires.ftc.teamcode.subsystems.Lifter;
import org.firstinspires.ftc.teamcode.subsystems.Transfer;

@Disabled
@TeleOp(name = "One Controller TeleOp", group="Testing")
public class OneController extends OpMode {
    private Robot robot;
    private GamepadEx driver1;
    private Drivetrain.DriveState driveState;
    private double limiter;

    @Override
    public void init() {
        robot = new Robot(hardwareMap, telemetry);
        driver1 = new GamepadEx(gamepad1);

        driveState = Drivetrain.DriveState.ROBOT_CENTRIC;
        limiter = 0.5;

        // Initialize turret
        CommandScheduler.getInstance().schedule(robot.resetTurret());

        // Drive State Button
        driver1.getGamepadButton(GamepadKeys.Button.TOUCHPAD)
                .whenPressed(new ConditionalCommand(
                        new InstantCommand(() -> driveState = Drivetrain.DriveState.ROBOT_CENTRIC),
                        new InstantCommand(() -> driveState = Drivetrain.DriveState.FIELD_CENTRIC),
                        () -> (driveState == Drivetrain.DriveState.FIELD_CENTRIC)
                ));

        // Fast Button
        driver1.getGamepadButton(GamepadKeys.Button.RIGHT_BUMPER)
                .whenHeld(new InstantCommand(() -> limiter = 0.8))
                .whenReleased(new InstantCommand(() -> limiter = 0.5));

        // Intake Start/Stop Button
        driver1.getGamepadButton(GamepadKeys.Button.DPAD_UP)
                .whenPressed(new ConditionalCommand(
                        robot.stopIntake(),
                        robot.startIntake(),
                        () -> (robot.getIntakeState() == Intake.IntakeState.ON)
                ));

        // Feeder Toggle
        driver1.getGamepadButton(GamepadKeys.Button.CROSS)
                .whenPressed(new ConditionalCommand(
                        robot.stopFeeder(),
                        robot.startFeeder(),
                        () -> (robot.getFeederState() != Feeder.FeederState.OFF)
                ));

        // Launcher Start/Stop Button
        driver1.getGamepadButton(GamepadKeys.Button.TRIANGLE)
                .whenPressed(new ConditionalCommand(
                        robot.stopLauncher(),
                        robot.startLauncher(),
                        () -> (robot.isLauncherActive())
                ));

        // Switcher Position Toggle
        driver1.getGamepadButton(GamepadKeys.Button.CIRCLE)
                .whenPressed(new ConditionalCommand(
                        robot.setSwitcher(Launcher.SwitcherPosition.POLLEN),
                        robot.setSwitcher(Launcher.SwitcherPosition.NECTAR),
                        () -> (robot.getSwitcherPosition() == Launcher.SwitcherPosition.NECTAR)
                ));

        // Transfer Toggle
        driver1.getGamepadButton(GamepadKeys.Button.DPAD_RIGHT)
                .whenPressed(new ConditionalCommand(
                        robot.stopTransfer(),
                        robot.startTransfer(),
                        () -> (robot.getTransferState() == Transfer.TransferState.ON)
                ));

        // Gate Toggle
        driver1.getGamepadButton(GamepadKeys.Button.DPAD_RIGHT)
                .whenPressed(new ConditionalCommand(
                        robot.closeGate(),
                        robot.openGate(),
                        () -> (robot.getGatePosition() == Lifter.GatePosition.OPEN)
                ));

//        // Autoaim
//        driver1.getGamepadButton(GamepadKeys.Button.CROSS)
//                .whenPressed(robot.autoaim());

        // Telemetry
        telemetry.addData("Status", "Initialized");
        telemetry.addData("Drive Mode", driveState);
        telemetry.update();
    }

    @Override
    public void loop() {
        CommandScheduler.getInstance().run();
        driver1.readButtons();

        robot.drive(driveState, driver1, limiter);

        telemetry.addData("Alliance", TransferData.ALLIANCE);
        telemetry.addData("Drive Mode", driveState);
        telemetry.addData("Drive Limiter", limiter);
        robot.getTelemetry();
        telemetry.update();
    }

    @Override
    public void stop() {
        // Reset Command Scheduler
        CommandScheduler.getInstance().reset();
    }
}
