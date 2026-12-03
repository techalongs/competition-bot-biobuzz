package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.motors.CRServo;
import com.seattlesolvers.solverslib.hardware.motors.CRServoGroup;

public class Feeder extends SubsystemBase {
    private final CRServoGroup feeders;
    // Remember what we commanded: reading power back from the hardware can be
    // slightly off (hub rounding), so exact comparisons on it are unreliable.
    private boolean active = false;

    public Feeder(HardwareMap hardwareMap, String leftFeeder, String rightFeeder) {
        CRServo lFeeder = new CRServo(hardwareMap, leftFeeder);
        CRServo rFeeder = new CRServo(hardwareMap, rightFeeder);

        lFeeder.setInverted(false);
        rFeeder.setInverted(true);

        feeders = new CRServoGroup(lFeeder, rFeeder);
    }

    public void start() {
        feeders.set(1);
        active = true;
    }

    public void stop() {
        feeders.set(0);
        active = false;
    }

    public boolean isActive() {
        return active;
    }

    public double getPower() {
        return feeders.getRawPower();
    }
}
