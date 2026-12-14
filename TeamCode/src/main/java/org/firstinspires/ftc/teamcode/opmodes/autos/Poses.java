package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.pedropathing.api.PoseFactory;
import com.pedropathing.math.Pose;


public final class Poses {
    private static final double CENTER_X = 70.75;
    private static final double CENTER_Y = 70.75;

    public static final PoseFactory RED_FACTORY = PoseFactory.degrees();
    public static final PoseFactory BLUE_FACTORY = RED_FACTORY.mirrorAroundPoint(CENTER_X, CENTER_Y);

    public static double[] START = new double[] {62, 132, 270};
    //public static double[] SHOOT = new double[] {48, 32, 60};
    public static double[] SHOOT = new double[] {62, 120, 270};
    public static double[] CONTROL = new double[] {24, 25, 90};
    public static double[] PARK = new double[] {13, 116, 270};

    public static Pose getPose(PoseFactory factory, double[] pose) {
        return factory.of(pose[0], pose[1], pose[2]);
    }
}
