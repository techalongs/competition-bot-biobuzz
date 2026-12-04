package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.motors.Motor;
import com.seattlesolvers.solverslib.hardware.motors.MotorEx;
import com.seattlesolvers.solverslib.hardware.motors.MotorGroup;

public class Intake extends SubsystemBase {
    private final MotorGroup intake;
    // Remember what we commanded: reading power back from the hardware can be
    // slightly off (hub rounding), so exact comparisons on it are unreliable.
    private IntakeState state = IntakeState.OFF;

    public enum IntakeState {
        ON(0.75),
        REVERSE(-0.75),
        OFF(0);
        final double power;
        IntakeState(double power) {
            this.power = power;
        }
    }

    public Intake(HardwareMap hardwareMap, String rIntake, String lIntake) {
        MotorEx rightIntake = new MotorEx(hardwareMap, rIntake);
        MotorEx leftIntake = new MotorEx(hardwareMap, lIntake);

        rightIntake.setZeroPowerBehavior(Motor.ZeroPowerBehavior.BRAKE);
        rightIntake.setInverted(true);
        rightIntake.setRunMode(Motor.RunMode.RawPower);

        leftIntake.setZeroPowerBehavior(Motor.ZeroPowerBehavior.BRAKE);
        leftIntake.setInverted(false);
        leftIntake.setRunMode(Motor.RunMode.RawPower);

        intake = new MotorGroup(rightIntake, leftIntake);
    }

    /** Sets the intake to run forward (ON), backward (REVERSE) or not at all (OFF). */
    public void setState(IntakeState newState) {
        this.intake.set(newState.power);
        this.state = newState;
    }

    public void start() {
        setState(IntakeState.ON);
    }

    public void stop() {
        setState(IntakeState.OFF);
    }

    public void eject() {
        setState(IntakeState.REVERSE);
    }

    public IntakeState getIntakeState() {
        return state;
    }
}
