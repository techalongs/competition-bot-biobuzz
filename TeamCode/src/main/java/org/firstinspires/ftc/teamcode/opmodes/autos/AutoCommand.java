package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.pedropathing.follower.Follower;
import com.seattlesolvers.solverslib.command.SequentialCommandGroup;
import com.seattlesolvers.solverslib.command.WaitCommand;

import org.firstinspires.ftc.teamcode.Robot;

public class AutoCommand extends SequentialCommandGroup {
    public final int DELAY = 0;

    public AutoCommand(Robot robot, Follower follower) {
        addCommands(
                new WaitCommand(DELAY),
                robot.startLauncher(),
                robot.startTransfer(),
                robot.startFeeder()
        );
    }
}
