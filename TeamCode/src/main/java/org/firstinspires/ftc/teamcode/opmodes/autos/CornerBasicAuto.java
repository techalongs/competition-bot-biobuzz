package org.firstinspires.ftc.teamcode.opmodes.autos;

import static com.pedropathing.api.Paths.line;

import com.pedropathing.api.PoseFactory;
import com.pedropathing.follower.Follower;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.seattlesolvers.solverslib.command.CommandScheduler;
import com.seattlesolvers.solverslib.pedroCommand.FollowPathCommand;

import org.firstinspires.ftc.teamcode.pedro.Constants;

@Autonomous(name = "Corner Basic Auto")
public class CornerBasicAuto extends OpMode {

    private Follower follower;
    private final PoseFactory p = PoseFactory.degrees();

    private final Pose startPose = p.of(132, 8.75, 90);
    private final Pose park = p.of(132, 25, 90);


    @Override
    public void init() {
        // The scheduler is a singleton: clear commands left over from a previous OpMode.
        CommandScheduler.getInstance().reset();

       // follower = Constants.create(hardwareMap);
        follower.setPose(startPose);

        telemetry.addData("Status", "Initialized");
        telemetry.update();
    }

    @Override
    public void start() {
        // Robot must not move during init, so the path is scheduled when Start is pressed.
        CommandScheduler.getInstance().schedule(
                new FollowPathCommand(follower, parkPath(), true, .5).setGlobalMaxPower(1.0));
    }

    @Override
    public void loop() {
        // Pedro only drives the motors when update() is called every loop,
        // and the command only runs when the scheduler runs.
        follower.update();
        CommandScheduler.getInstance().run();

        // Feedback to Driver Hub for debugging
        telemetry.addData("X", follower.pose().x());
        telemetry.addData("Y", follower.pose().y());
        telemetry.addData("Heading", Math.toDegrees(follower.pose().heading()));
        telemetry.addData("Follower Mode", follower.mode());
        telemetry.update();
    }

    private Path parkPath() {
        return line(startPose, park).linear(startPose, park);
    }

}
