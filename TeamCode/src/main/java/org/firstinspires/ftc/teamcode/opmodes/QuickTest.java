package org.firstinspires.ftc.teamcode.opmodes;

import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.Servo;
import com.qualcomm.robotcore.hardware.TouchSensor;

import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;

@TeleOp(name = "Testing OpMode", group = "Testing")
public class QuickTest extends OpMode {
    private TouchSensor top;
    private TouchSensor bottom;

    private Servo lifter;
    private GoBildaPinpointDriver pinpoint;

    @Override
    public void init() {
        top = hardwareMap.get(TouchSensor.class, "lifterUp");
        bottom = hardwareMap.get(TouchSensor.class, "lifterDown");
        pinpoint = hardwareMap.get(GoBildaPinpointDriver.class, "pinpoint");

        lifter = hardwareMap.get(Servo.class, "lifterKicker");
        lifter.setDirection(Servo.Direction.REVERSE);

        telemetry.addData("Status", "Initialized");
        telemetry.update();
    }

    @Override
    public void loop() {
        pinpoint.update();

        telemetry.addData("Top", top.isPressed());
        telemetry.addData("Bottom", bottom.isPressed());
        telemetry.addData("X", pinpoint.getPosX(DistanceUnit.INCH));
        telemetry.addData("Y", pinpoint.getPosY(DistanceUnit.INCH));
        telemetry.addData("Y Encoder", pinpoint.getEncoderY());

        telemetry.update();
    }
}
