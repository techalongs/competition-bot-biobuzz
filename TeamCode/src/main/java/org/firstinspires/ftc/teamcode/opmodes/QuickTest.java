package org.firstinspires.ftc.teamcode.opmodes;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.Servo;
import com.qualcomm.robotcore.hardware.TouchSensor;

@TeleOp(name = "Testing OpMode", group = "Testing")
public class QuickTest extends OpMode {
    private TouchSensor top;
    private TouchSensor bottom;

    private Servo lifter;

    @Override
    public void init() {
        top = hardwareMap.get(TouchSensor.class, "lifterUp");
        bottom = hardwareMap.get(TouchSensor.class, "lifterDown");

        lifter = hardwareMap.get(Servo.class, "lifterKicker");
        lifter.setDirection(Servo.Direction.REVERSE);

        telemetry.addData("Status", "Initialized");
        telemetry.update();
    }

    @Override
    public void loop() {
        telemetry.addData("Top", top.isPressed());
        telemetry.addData("Bottom", bottom.isPressed());

        lifter.setPosition(1);
        telemetry.addData("Kicker Position", lifter.getPosition());

        telemetry.update();
    }
}
