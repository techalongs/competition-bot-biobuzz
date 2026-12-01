package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.TouchSensor;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.motors.CRServo;
import com.seattlesolvers.solverslib.hardware.servos.ServoEx;

import org.firstinspires.ftc.teamcode.hardware.LimitSwitch;

public class Lifter extends SubsystemBase {
    private final CRServo lifter;
    private final ServoEx starter;
    private final ServoEx gate;
    private final LimitSwitch top;
    private final LimitSwitch bottom;

    public enum GatePosition {
        OPEN(0.4),
        CLOSE(0);

        final double pos;
        GatePosition(double pos) {
            this.pos = pos;
        }
    }

    public Lifter(HardwareMap hardwareMap, String lifter, String starter, String gate, String top, String bottom) {
        this.lifter = new CRServo(hardwareMap, lifter);
        this.lifter.setInverted(false);

        this.starter = new ServoEx(hardwareMap, starter);
        this.starter.setInverted(false);

        this.gate = new ServoEx(hardwareMap, gate);
        this.gate.setInverted(false);

        this.top = new LimitSwitch(hardwareMap, top);
        this.bottom = new LimitSwitch(hardwareMap, bottom);
    }

    public void raise() {
        this.lifter.set(1);
    }

    public void lower() {
        this.lifter.set(0);
    }

    public void lowerStarter() {
        this.starter.set(0.5);
    }

    public void raiseStarter() {
        this.starter.set(0);
    }

    public void openGate() {
        this.gate.set(GatePosition.OPEN.pos);
    }

    public void closeGate() {
        this.gate.set(GatePosition.CLOSE.pos);
    }

    public GatePosition getGatePosition() {
        return (this.gate.getRawPosition() == GatePosition.OPEN.pos) ?
                GatePosition.OPEN : GatePosition.CLOSE;
    }

    public double getLifterPower() {
        return this.lifter.getRawPower();
    }

    public boolean[] getLimitSwitches() {
        return new boolean[] {bottom.isPressed(), top.isPressed()};
    }
}
