package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.pedropathing.api.PoseFactory;
import com.pedropathing.math.Pose;

public enum Poses {
    START(56, 10, 90),
    CONTROL(26, 16, 90),
    PARK(13, 95, 90);

    private final PoseFactory factory = PoseFactory.radians();
    Pose pose;
    Poses(double x, double y, double heading) {
        this.pose = factory.of(x, y, heading);
    }
}
