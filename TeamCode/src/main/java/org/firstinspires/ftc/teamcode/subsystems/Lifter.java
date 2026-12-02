package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.TouchSensor;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.motors.CRServo;
import com.seattlesolvers.solverslib.hardware.servos.ServoEx;

public class Lifter extends SubsystemBase {
    private final CRServo lifter;
    private final ServoEx kicker;
    private final ServoEx gate;
    private final TouchSensor lifterTop;
    private final TouchSensor lifterBottom;

    public enum GatePosition {
        OPEN(0.4),
        CLOSE(0);

        final double pos;
        GatePosition(double pos) {
            this.pos = pos;
        }
    }

    public Lifter(HardwareMap hardwareMap, String lifterName, String kickerName, String gateName, String topSensorName, String bottomSensorName) {
        this.lifter = new CRServo(hardwareMap, lifterName);
        this.lifter.setInverted(false);

        this.kicker = new ServoEx(hardwareMap, kickerName);
        this.kicker.setInverted(false);

        this.gate = new ServoEx(hardwareMap, gateName);
        this.gate.setInverted(false);

        lifterTop = hardwareMap.get(TouchSensor.class, topSensorName);
        lifterBottom = hardwareMap.get(TouchSensor.class, bottomSensorName);
    }

    public void raiseLifter() {
        while (!lifterTop.isPressed()) {
            this.lifter.set(1);
        }
    }

    public void lowerLifter() {
        while (!lifterBottom.isPressed()) {
            this.lifter.set(0);
        }
    }

    public void lowerStarter() {
        this.kicker.set(0.5);
    }

    public void raiseStarter() {
        this.kicker.set(0);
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

}
