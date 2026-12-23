package org.firstinspires.ftc.teamcode.subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.seattlesolvers.solverslib.command.SubsystemBase;
import com.seattlesolvers.solverslib.hardware.servos.ServoEx;

public class FlowerEater extends SubsystemBase {

    private final ServoEx flowerEater;
    private EaterPosition eaterPosition = EaterPosition.UP;

    public enum EaterPosition {
        UP(1),
        Down(0);

        final double pos;
        EaterPosition(double pos){
            this.pos = pos;
        }
    }

    public FlowerEater (HardwareMap hardwareMap, String flowerEatername) {
        this.flowerEater = new ServoEx(hardwareMap, flowerEatername);
        this.flowerEater.setInverted(false);
    }

    private void setFlowerEater(EaterPosition position) {
        this.flowerEater.set(position.pos);
        this.eaterPosition = position;
    }

    public void raiseFlowerEater() {
        setFlowerEater(EaterPosition.UP);
    }
    public void lowerFlowerEater() {
        setFlowerEater(EaterPosition.Down);
    }
    public EaterPosition getFlowerEaterPosition() {
        return eaterPosition;
    }

}
