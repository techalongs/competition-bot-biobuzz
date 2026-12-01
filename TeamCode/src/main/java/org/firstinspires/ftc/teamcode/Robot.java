package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.command.Command;
import com.seattlesolvers.solverslib.command.DeferredCommand;
import com.seattlesolvers.solverslib.command.InstantCommand;
import com.seattlesolvers.solverslib.command.LambdaCommand;
import com.seattlesolvers.solverslib.gamepad.GamepadEx;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.hardware.NewIMU;
import org.firstinspires.ftc.teamcode.opmodes.TransferData;
import org.firstinspires.ftc.teamcode.subsystems.Drivetrain;
import org.firstinspires.ftc.teamcode.subsystems.Feeder;
import org.firstinspires.ftc.teamcode.subsystems.Intake;
import org.firstinspires.ftc.teamcode.subsystems.Launcher;
import org.firstinspires.ftc.teamcode.subsystems.Lifter;
import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;

import java.util.List;
import org.firstinspires.ftc.teamcode.subsystems.Transfer;

public class Robot {
    private final Drivetrain drivetrain;
    private final Intake intake;
    private final Feeder feeder;
    private final Transfer transfer;
    private final Launcher launcher;
    private final Lifter lifter;
    private final Telemetry telemetry;
    private final NewIMU imu;

    public Robot(HardwareMap hardwareMap, Telemetry telemetry) {
        imu = new NewIMU(hardwareMap, "imu");
        drivetrain = new Drivetrain(hardwareMap, "frontLeft", "frontRight", "backLeft", "backRight", imu);
        intake = new Intake(hardwareMap, "rightIntake", "leftIntake");
        feeder = new Feeder(hardwareMap, "leftFeeder", "rightFeeder");
        transfer = new Transfer(hardwareMap, "auger", "elevator");

        launcher = new Launcher(hardwareMap, "flywheel", "turret", "switcher", "webcam");
        // launcher.setDefaultCommand(autoaim()); TODO: Fix

        lifter = new Lifter(hardwareMap, "lifter", "starter", "gate", "lifterTop", "lifterBottom");

        this.telemetry = telemetry;
    }

    public void drive(Drivetrain.DriveState state, GamepadEx gamepad, double limiter) {
        if (state == Drivetrain.DriveState.ROBOT_CENTRIC) drivetrain.driveRobotCentric(gamepad, limiter);
        else if (state == Drivetrain.DriveState.FIELD_CENTRIC) drivetrain.driveFieldCentric(gamepad, limiter);
        else throw new IllegalArgumentException("Not a valid Drive State");
    }

    public Command startIntake() {
        return new InstantCommand(intake::start);
    }

    public Command stopIntake() {
        return new InstantCommand(intake::stop);
    }

    public Command ejectIntake() {
        return new InstantCommand(intake::eject);
    }

    public Command startFeeder() {
        return new InstantCommand(feeder::start);
    }

    public Command stopFeeder() {
        return new InstantCommand(feeder::stop);
    }

    public Command startTransfer() {
        return new InstantCommand(transfer::start);
    }

    public Command stopTransfer() {
        return new InstantCommand(transfer::stop);
    }

    public Command ejectTransfer() {
        return new InstantCommand(transfer::eject);
    }

    public Command startLauncher() {
        return new InstantCommand(launcher::startLauncher);
    }

    public Command stopLauncher() {
        return new InstantCommand(launcher::stopLauncher);
    }

    public Command resetTurret() {
        return new InstantCommand(launcher::resetTurret);
    }

    public Command autoaim() {
        return new DeferredCommand(() -> {
            AprilTagClusterDetection cluster = launcher.getCluster();
            if (cluster == null) return new InstantCommand();
            return new InstantCommand(() -> launcher.aim(cluster));
        }, List.of(launcher));
    }

    public Command setSwitcher(Launcher.SwitcherPosition position) {
        return new InstantCommand(() -> launcher.setPosition(position));
    }

    public Command raiseLifter() {
        return new LambdaCommand()
                .setExecute(() -> {
                    lifter.raiseStarter();
                    lifter.raise();
                })
                .setIsFinished(() -> lifter.getLimitSwitches()[1])
                .setEnd(lifter::lowerStarter);
    }

    public Command lowerLifter() {
        return new LambdaCommand()
                .setExecute(lifter::lower)
                .setIsFinished(() -> lifter.getLimitSwitches()[0]);
    }

    public Command openGate() {
        return new InstantCommand(lifter::openGate);
    }

    public Command closeGate() {
        return new InstantCommand(lifter::closeGate);
    }

    public Intake.IntakeState getIntakeState() {
        return intake.getIntakeState();
    }

    public boolean isFeederActive() {
        return feeder.getPower() != 0;
    }
    public Transfer.TransferState getTransferState() {
        return transfer.getTransferState();
    }

    public boolean isLauncherActive() {
        return launcher.getPower() != 0;
    }

    public Launcher.SwitcherPosition getSwitcherPosition() {
        return launcher.getSwitcherPosition();
    }

    public boolean isLifterDown() {
        return lifter.getLimitSwitches()[0];
    }

    public Lifter.GatePosition getGatePosition() {
        return lifter.getGatePosition();
    }

    public Telemetry getTelemetry() {
        telemetry.addData("Launcher Power", launcher.getPower());
        telemetry.addData("Switcher Position", launcher.getSwitcherPosition());
        telemetry.addData("Turret Angle", launcher.getAngle());
        telemetry.addData("Detection Angle", launcher.getClusterAngle());
        telemetry.addLine("--------------------");
        telemetry.addData("Intake State", intake.getIntakeState());
        telemetry.addData("Transfer State", transfer.getTransferState());
        telemetry.addData("Feeder Power", feeder.getPower());
        telemetry.addLine("--------------------");
        telemetry.addData("Lifter Power", lifter.getLifterPower());
        telemetry.addData("Lifter Limit Switches", lifter.getGatePosition());
        telemetry.addData("Gate Position", lifter.getGatePosition());
        telemetry.addLine("--------------------");
        telemetry.addData("Alliance", TransferData.ALLIANCE);
        return telemetry;
    }
}
