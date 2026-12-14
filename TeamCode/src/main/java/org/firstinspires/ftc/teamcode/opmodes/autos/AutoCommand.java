package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.pedropathing.api.Paths;
import com.pedropathing.api.PoseFactory;
import com.pedropathing.follower.Follower;
import com.pedropathing.paths.Path;
import com.seattlesolvers.solverslib.command.SequentialCommandGroup;
import com.seattlesolvers.solverslib.command.WaitCommand;
import com.seattlesolvers.solverslib.command.WaitUntilCommand;
import com.seattlesolvers.solverslib.pedroCommand.FollowPathCommand;

import org.firstinspires.ftc.teamcode.Robot;
import org.firstinspires.ftc.teamcode.opmodes.TransferData;
import org.firstinspires.ftc.teamcode.subsystems.Launcher;

public class AutoCommand extends SequentialCommandGroup {
    public final int DELAY = 10000;

    public AutoCommand(Robot robot, Follower follower) {
        addCommands(
                new WaitCommand(DELAY),
//                robot.startLauncher(),
//                robot.startTransfer(),
                new FollowPathCommand(follower, linearLine(Poses.START, Poses.SHOOT), true),
//                new WaitUntilCommand(() -> robot.getLauncherVelocity() > Launcher.LauncherVelocity.POLLEN_HIVE.vel - 5),
//                robot.startFeeder(),
//                new WaitCommand(5000),
//                robot.stopFeeder(),
//                robot.stopTransfer(),
//                robot.stopLauncher(),
                new FollowPathCommand(follower, linearLine(Poses.SHOOT, Poses.PARK), true)
        );
    }

    private Path linearLine(double[] pose1, double[] pose2) {
        PoseFactory factory;
        if (TransferData.ALLIANCE.equals("Red"))  factory = Poses.RED_FACTORY;
        else factory = Poses.BLUE_FACTORY;

        return Paths.line(Poses.getPose(factory, pose1), Poses.getPose(factory, pose2))
                .linear(Poses.getPose(factory, pose1), Poses.getPose(factory, pose2));
    }

    private Path curveLine(double[] pose1, double[] pose2, double[] pose3) {
        PoseFactory factory;
        if (TransferData.ALLIANCE.equals("Red"))  factory = Poses.RED_FACTORY;
        else factory = Poses.BLUE_FACTORY;

        return Paths.curve(Poses.getPose(factory, pose1), Poses.getPose(factory, pose2), Poses.getPose(factory, pose3))
                .linear(Poses.getPose(factory, pose1), Poses.getPose(factory, pose2));
    }
}
