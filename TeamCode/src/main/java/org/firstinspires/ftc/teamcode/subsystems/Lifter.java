package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareDevice;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.TouchSensor;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.motors.CRServo;
import com.seattlesolvers.solverslib.hardware.servos.ServoEx;

import org.firstinspires.ftc.robotcontroller.external.samples.SensorTouch;

public class Lifter extends SubsystemBase {
    private final CRServo lifter;
    private final ServoEx starter;
    private final ServoEx gate;
//    private final TouchSensor lifterTop;
//    private final TouchSensor lifterBottom;

    // TODO: Need to add limit switch on lifter, probably magnetic
    // TODO: Then, finish lifter code

    public enum GatePosition {
        OPEN(0.4),
        CLOSE(0);

        final double pos;
        GatePosition(double pos) {
            this.pos = pos;
        }
    }

    public Lifter(HardwareMap hardwareMap, String lifter, String starter, String gate) {
        this.lifter = new CRServo(hardwareMap, lifter);
        this.lifter.setInverted(false);

        this.starter = new ServoEx(hardwareMap, starter);
        this.starter.setInverted(false);

        this.gate = new ServoEx(hardwareMap, gate);
        this.gate.setInverted(false);

     //   this.lifterBottom = new

            @Override
            public boolean isPressed() {
                return false;
            }

            @Override
            public Manufacturer getManufacturer() {
                return null;
            }

            @Override
            public String getDeviceName() {
                return "";
            }

            @Override
            public String getConnectionInfo() {
                return "";
            }

            @Override
            public int getVersion() {
                return 0;
            }

            @Override
            public void resetDeviceConfigurationForOpMode() {

            }

            @Override
            public void close() {

            }
        }
    }

    public void raiseLifter() {
        this.lifter.set(1);
    }

    public void lowerLifter() {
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
}
