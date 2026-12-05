package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.motors.CRServo;
import com.seattlesolvers.solverslib.hardware.motors.CRServoGroup;

public class Feeder extends SubsystemBase {
    private final CRServoGroup feeders;
    // Remember what we commanded: reading power back from the hardware can be
    // slightly off (hub rounding), so exact comparisons on it are unreliable.
    private FeederState state = FeederState.OFF;

    public enum FeederState {
        ON(1),
        REVERSE(-1),
        OFF(0);
        final int power;
        FeederState(int power) {
            this.power = power;
        }
    }

    public Feeder(HardwareMap hardwareMap, String leftFeeder, String rightFeeder) {
        CRServo lFeeder = new CRServo(hardwareMap, leftFeeder);
        CRServo rFeeder = new CRServo(hardwareMap, rightFeeder);

        lFeeder.setInverted(false);
        rFeeder.setInverted(true);

        feeders = new CRServoGroup(lFeeder, rFeeder);
    }

    /** Sets the feeder to run forward (ON), backward (REVERSE) or not at all (OFF). */
    public void setState(FeederState newState) {
        this.feeders.set(newState.power);
        this.state = newState;
    }

    public void start() {
        setState(FeederState.ON);
    }

    public void stop() {
        setState(FeederState.OFF);
    }

    public void eject() {
        setState(FeederState.REVERSE);
    }

    public FeederState getFeederState() {
        return state;
    }

    public double getPower() {
        return feeders.getRawPower();
    }
}
