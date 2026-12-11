package org.firstinspires.ftc.teamcode.opmodes;

import com.qualcomm.robotcore.eventloop.opmode.Disabled;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.seattlesolvers.solverslib.gamepad.GamepadEx;
import com.seattlesolvers.solverslib.gamepad.GamepadKeys;
import com.seattlesolvers.solverslib.hardware.motors.Motor;
import com.seattlesolvers.solverslib.hardware.motors.MotorEx;

@Disabled
@TeleOp(name="Flywheel PID Tuner", group="Testing")
public class PIDTuner extends OpMode {
    private GamepadEx gamepad;
    private MotorEx flywheel;
    private String setting;

    @Override
    public void init() {
        gamepad = new GamepadEx(gamepad1);

        flywheel = new MotorEx(hardwareMap, "flywheel");
        flywheel.setZeroPowerBehavior(Motor.ZeroPowerBehavior.FLOAT);
        flywheel.setInverted(false);
        flywheel.setRunMode(Motor.RunMode.VelocityControl);

        flywheel.setVeloCoefficients(0, 0, 0); // D is normally 0 for flywheel
        flywheel.setFeedforwardCoefficients(0, 0, 0);

        setting = "F";

        gamepad.getGamepadButton(GamepadKeys.Button.CROSS)
                .whenPressed(() -> setting = "F");

        gamepad.getGamepadButton(GamepadKeys.Button.TRIANGLE)
                .whenPressed(() -> setting = "P");

        gamepad.getGamepadButton(GamepadKeys.Button.CIRCLE)
                .whenPressed(() -> setting = "I");

        gamepad.getGamepadButton(GamepadKeys.Button.SQUARE)
                .whenPressed(() -> setting = "D");

        telemetry.addData("Status", "Initialized");
        telemetry.update();
    }

    @Override
    public void loop() {
        flywheel.setVelocity(1);

        telemetry.addData("Motor Position", flywheel.motor.getCurrentPosition());
        telemetry.addData("Raw Power", flywheel.getRawPower());

    }
}
