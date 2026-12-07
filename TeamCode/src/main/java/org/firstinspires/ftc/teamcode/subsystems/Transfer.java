package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.hardware.motors.CRServo;
import com.seattlesolvers.solverslib.hardware.motors.Motor;
import com.seattlesolvers.solverslib.hardware.motors.MotorEx;
import com.seattlesolvers.solverslib.hardware.motors.MotorGroup;

public class Transfer {
    private final MotorGroup transfer;
    // Remember what we commanded: reading power back from the hardware can be
    // slightly off (hub rounding), so exact comparisons on it are unreliable.
    private TransferState state = TransferState.OFF;

    public enum TransferState {
        ON(1),
        REVERSE(-1),
        OFF(0);
        final int power;
        TransferState(int power) {
            this.power = power;
        }
    }

    public Transfer(HardwareMap hardwareMap, String augerName, String elevatorName) {
        CRServo auger = new CRServo(hardwareMap, augerName);
        auger.setInverted(false);

        MotorEx elevator = new MotorEx(hardwareMap, elevatorName);
        elevator.setZeroPowerBehavior(Motor.ZeroPowerBehavior.BRAKE);
        elevator.setInverted(true);
        elevator.setRunMode(Motor.RunMode.RawPower);

        this.transfer = new MotorGroup(elevator, auger);
    }

    /** Sets the transfer to run forward (ON), backward (REVERSE) or not at all (OFF). */
    public void setState(TransferState newState) {
        this.transfer.set(newState.power);
        this.state = newState;
    }

    public void start() {
        setState(TransferState.ON);
    }

    public void stop() {
        setState(TransferState.OFF);
    }

    public void eject() {
        setState(TransferState.REVERSE);
    }

    public TransferState getTransferState() {
        return state;
    }
}
