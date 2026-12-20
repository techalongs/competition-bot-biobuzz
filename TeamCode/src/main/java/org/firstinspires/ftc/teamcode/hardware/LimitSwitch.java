package org.firstinspires.ftc.teamcode.hardware;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.TouchSensor;
import com.seattlesolvers.solverslib.hardware.HardwareDevice;


public class LimitSwitch implements HardwareDevice {
    private final TouchSensor touchSensor;

    public LimitSwitch(TouchSensor touchSensor) {
        this.touchSensor = touchSensor;
    }

    public LimitSwitch(HardwareMap hardwareMap, String name) {
        this(hardwareMap.get(TouchSensor.class, name));
    }

    public boolean isPressed() {
        return touchSensor.isPressed();
    }

    public double getValue() {
        return touchSensor.getValue();
    }

    @Override
    public void disable() {
        touchSensor.close();
    }

    @Override
    public String getDeviceType() {
        return touchSensor.getDeviceName();
    }
}
