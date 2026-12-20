package org.firstinspires.ftc.teamcode.hardware;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.Servo;
import com.seattlesolvers.solverslib.hardware.HardwareDevice;

public class LED implements HardwareDevice {

    public enum Color {
        RED(0.277),
        GREEN(0.5),
        BLUE(0.611),
        YELLOW(0.388);

        private final double pos;

        Color(double pos) {
            this.pos = pos;
        }
    }

    private final Servo led;

    public LED(Servo led) {
        this.led = led;
    }

    public LED(HardwareMap hardwareMap, String name) {
        this(hardwareMap.get(Servo.class, name));
    }

    public void setColor(Color color) {
        this.led.setPosition(color.pos);
    }

    @Override
    public void disable() {
        this.led.close();
    }

    @Override
    public String getDeviceType() {
        return "GoBILDA RGB Indicator Light";
    }
}
