package org.firstinspires.ftc.teamcode.opmodes;

import com.qualcomm.robotcore.eventloop.opmode.Disabled;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.util.ReadWriteFile;
import com.seattlesolvers.solverslib.command.CommandScheduler;
import com.seattlesolvers.solverslib.command.InstantCommand;
import com.seattlesolvers.solverslib.command.WaitCommand;
import com.seattlesolvers.solverslib.gamepad.GamepadEx;
import com.seattlesolvers.solverslib.gamepad.GamepadKeys;
import com.seattlesolvers.solverslib.hardware.motors.Motor;
import com.seattlesolvers.solverslib.hardware.motors.MotorEx;

import org.firstinspires.ftc.robotcore.internal.system.AppUtil;

import java.io.File;

@Disabled
@TeleOp(name="Flywheel Feedforward Tuner", group="Testing")
public class FeedforwardTuner extends OpMode {
    private GamepadEx gamepad;
    private MotorEx flywheel;
    private File values;
    private String setting;
    private double value = 0;

    @Override
    public void init() {
        gamepad = new GamepadEx(gamepad1);

        flywheel = new MotorEx(hardwareMap, "flywheel", Motor.GoBILDA.BARE);
        flywheel.setZeroPowerBehavior(Motor.ZeroPowerBehavior.FLOAT);
        flywheel.setInverted(false);
        flywheel.setRunMode(Motor.RunMode.RawPower);

        flywheel.setVeloCoefficients(0, 0, 0); // DO NOT CHANGE
        flywheel.setFeedforwardCoefficients(0, 0, 0); // kA not used

        values = AppUtil.getInstance().getSettingsFile("values.txt");
        setting = "S";

        gamepad.getGamepadButton(GamepadKeys.Button.CROSS)
                .whenPressed(() -> setting = "S");

        gamepad.getGamepadButton(GamepadKeys.Button.CIRCLE)
                .whenPressed(() -> setting = "V");

        gamepad.getGamepadButton(GamepadKeys.Button.SQUARE)
                .whenPressed(() -> setting = "A");

        gamepad.getGamepadButton(GamepadKeys.Button.DPAD_UP)
                .whenHeld(new InstantCommand(() -> value += 0.005));

        gamepad.getGamepadButton(GamepadKeys.Button.DPAD_DOWN)
                .whenHeld(new InstantCommand(() -> value -= 0.005));

        telemetry.addData("Status", "Initialized");
        telemetry.update();
    }

    @Override
    public void loop() {
        CommandScheduler.getInstance().run();
        gamepad.readButtons();

        switch (setting) {
            case "S":
                schedule(() -> flywheel.set(value));
                break;
            case "V":
                schedule(() -> value = flywheel.getVelocity());
                break;
            case "A":
                schedule(() -> ReadWriteFile.writeFile(values, flywheel.getVelocity() + "," + value));
                CommandScheduler.getInstance().schedule(new WaitCommand(500));
                break;
            default:
                break;
        }

        telemetry.addData(setting, value);
        telemetry.update();
    }

    private void schedule(Runnable runnable) {
        CommandScheduler.getInstance().schedule(new InstantCommand(runnable));
    }
}
