package org.firstinspires.ftc.teamcode.subsystems.pid;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.command.Command;
import com.seattlesolvers.solverslib.command.CommandBase;
import com.seattlesolvers.solverslib.command.DeferredCommand;
import com.seattlesolvers.solverslib.command.InstantCommand;
import com.seattlesolvers.solverslib.command.LambdaCommand;
import com.seattlesolvers.solverslib.gamepad.GamepadEx;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.hardware.NewIMU;
import org.firstinspires.ftc.teamcode.subsystems.Drivetrain;
import org.firstinspires.ftc.teamcode.subsystems.Feeder;
import org.firstinspires.ftc.teamcode.subsystems.Intake;
import org.firstinspires.ftc.teamcode.subsystems.Lifter;
import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;

import java.util.Arrays;
import java.util.Collections;
import org.firstinspires.ftc.teamcode.subsystems.Transfer;

/**
 * A copy of {@link org.firstinspires.ftc.teamcode.Robot} that uses {@link PIDLauncher}
 * instead of Launcher, and shows the launcher's target speed, power and whether it is at speed
 * in telemetry. Its {@link #feedWhenReady()} waits for the flywheel before feeding.
 * Only {@link PIDTwoController} uses it.
 */
public class PIDRobot {
    private final Drivetrain drivetrain;
    private final Intake intake;
    private final Feeder feeder;
    private final Transfer transfer;
    private final PIDLauncher launcher;
    private final Lifter lifter;
    private final Telemetry telemetry;
    private final NewIMU imu;

    public PIDRobot(HardwareMap hardwareMap, Telemetry telemetry) {
        imu = new NewIMU(hardwareMap, "imu");
        drivetrain = new Drivetrain(hardwareMap, "frontLeft", "frontRight", "backLeft", "backRight", imu);
        intake = new Intake(hardwareMap, "rightIntake", "leftIntake");
        feeder = new Feeder(hardwareMap, "leftFeeder", "rightFeeder");
        transfer = new Transfer(hardwareMap, "auger", "elevator");

        launcher = new PIDLauncher(hardwareMap, "flywheel", "turret", "switcher", "webcam");
        // launcher.setDefaultCommand(autoaim()); TODO: Fix

        lifter = new Lifter(hardwareMap, "lifterLifter", "lifterKicker", "lifterGate", "lifterUp", "lifterDown");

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

    public Command ejectFeeder() {
        return new InstantCommand(feeder::eject);
    }

    /**
     * Runs the feeder until the command is cancelled. Bind it with {@code whileActiveOnce} so
     * that happens when the trigger is let go.
     * <p>
     * If the launcher is running, the feeder waits until the flywheel is at speed, so the first
     * pollen isn't shot while the wheel is still spinning up. Once the feeder has started it
     * keeps running, even when a shot slows the flywheel, so a burst isn't held up between shots.
     * If the launcher is off, the feeder starts straight away, as it did before.
     */
    public Command feedWhenReady() {
        return new CommandBase() {
            private boolean feeding;

            @Override
            public void initialize() {
                feeding = false;
            }

            @Override
            public void execute() {
                if (!feeding && (!launcher.isRunning() || launcher.isAtSpeed())) {
                    feeder.start();
                    feeding = true;
                }
            }

            @Override
            public void end(boolean interrupted) {
                feeder.stop();
            }
        };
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

    public Command increaseLauncherSpeed() {
        return new InstantCommand(launcher::increaseShootVel);
    }

    public Command decreaseLauncherSpeed() {
        return new InstantCommand(launcher::decreaseShootVel);
    }

    /**
     * Pulls in with the intake and transfer and spins up the launcher, until the command is
     * cancelled. Bind it with {@code whenHeld} so that happens when the button is let go.
     * Each mechanism then goes back to what it was doing before, so a launcher started with
     * its own button keeps spinning. If another button changed a mechanism in the meantime,
     * that mechanism is left as it is.
     */
    public Command loadAndSpinUp() {
        return new CommandBase() {
            private Intake.IntakeState intakeBefore;
            private Transfer.TransferState transferBefore;
            private boolean launcherWasRunning;

            @Override
            public void initialize() {
                intakeBefore = intake.getIntakeState();
                transferBefore = transfer.getTransferState();
                launcherWasRunning = launcher.isRunning();
                intake.start();
                transfer.start();
                launcher.startLauncher();
            }

            @Override
            public void end(boolean interrupted) {
                if (intake.getIntakeState() == Intake.IntakeState.ON) intake.setState(intakeBefore);
                if (transfer.getTransferState() == Transfer.TransferState.ON) transfer.setState(transferBefore);
                if (launcher.isRunning() && !launcherWasRunning) launcher.stopLauncher();
            }
        };
    }

    /**
     * Runs the transfer, intake and feeder backward, until the command is cancelled. Bind it
     * with {@code whenHeld} so that happens when the button is let go. Each mechanism then
     * goes back to what it was doing before, unless another button changed it in the meantime.
     */
    public Command ejectAll() {
        return new CommandBase() {
            private Transfer.TransferState transferBefore;
            private Intake.IntakeState intakeBefore;
            private Feeder.FeederState feederBefore;

            @Override
            public void initialize() {
                transferBefore = transfer.getTransferState();
                intakeBefore = intake.getIntakeState();
                feederBefore = feeder.getFeederState();
                transfer.eject();
                intake.eject();
                feeder.eject();
            }

            @Override
            public void end(boolean interrupted) {
                if (transfer.getTransferState() == Transfer.TransferState.REVERSE) transfer.setState(transferBefore);
                if (intake.getIntakeState() == Intake.IntakeState.REVERSE) intake.setState(intakeBefore);
                if (feeder.getFeederState() == Feeder.FeederState.REVERSE) feeder.setState(feederBefore);
            }
        };
    }

    public Command resetTurret() {
        return new InstantCommand(launcher::resetTurret);
    }

    public Command autoaim() {
        return new DeferredCommand(() -> {
            AprilTagClusterDetection cluster = launcher.getCluster();
            if (cluster == null) return new InstantCommand();
            return new InstantCommand(() -> launcher.aim(cluster));
        }, Collections.singletonList(launcher));
    }

    public Command setSwitcher(PIDLauncher.SwitcherPosition position) {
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

    public Feeder.FeederState getFeederState() {
        return feeder.getFeederState();
    }
    public Transfer.TransferState getTransferState() {
        return transfer.getTransferState();
    }

    public boolean isLauncherActive() {
        return launcher.isRunning();
    }

    public PIDLauncher.SwitcherPosition getSwitcherPosition() {
        return launcher.getSwitcherPosition();
    }

    public boolean isLifterDown() {
        return lifter.getLimitSwitches()[0];
    }

    public Lifter.GatePosition getGatePosition() {
        return lifter.getGatePosition();
    }

    public void getTelemetry() {
        telemetry.addLine("--------------------");
        telemetry.addData("Launcher Target", launcher.getTargetVelocity());
        telemetry.addData("Launcher Velocity", launcher.getVelocity());
        telemetry.addData("Launcher Power", launcher.getPower());
        telemetry.addData("Launcher At Speed", launcher.isAtSpeed());
        telemetry.addData("Switcher Position", launcher.getSwitcherPosition());
        telemetry.addData("Turret Angle", launcher.getAngle());
        telemetry.addData("Detection Angle", launcher.getClusterAngle());
        telemetry.addLine("--------------------");
        telemetry.addData("Intake State", intake.getIntakeState());
        telemetry.addData("Transfer State", transfer.getTransferState());
        telemetry.addData("Feeder Power", feeder.getPower());
        telemetry.addLine("--------------------");
        telemetry.addData("Lifter Power", lifter.getLifterPower());
        telemetry.addData("Lifter Limit Switches", Arrays.toString(lifter.getLimitSwitches()));
        telemetry.addData("Gate Position", lifter.getGatePosition());
    }
}
