---
name: pedro-tuning
description: Guide Pedro Pathing 3 AutoTune on the team's mecanum and Pinpoint robot. Use for drivetrain direction checks, odometry calibration, Foresight tuning, interpreting tuner output, or diagnosing path tracking and endpoint errors.
---

# Pedro Pathing 3 tuning

Read `build.dependencies.gradle`, then `Tuning.java`, `Constants.java` and the relevant `procedures/*.java` under `TeamCode/src/main/java/org/firstinspires/ftc/teamcode/pedro/`. Follow the registered procedures. Other localizer files in that folder may be inactive.

Start with the student's symptom or last completed step. Give one next test, what should move, what to measure and when to stop. For existing results, inspect the data before suggesting another run.

## Before motion

The operator opens AutoTune on the robot network at `http://192.168.43.1:10158/` for the standard Control Hub address and tuning 1.0.1. **Continue can start an OpMode immediately.** Have the operator clear the full travel area including coast, return and turns, keep people clear, and have a way to cut power. Only some steps offer **Stop OpMode** in the browser. Never start motion, install or deploy without an explicit request.

Check the deployed revision against these known hazards before recommending a run.

- Tests defaults to **Line Test**. For a manual push, select **Pose Test** explicitly before continuing. The three path tests use 48 inches even if the operator enters a smaller distance.
- `PinpointOffsets` and several Foresight steps use `List.of`, unavailable on the project's Android 7.1 target. Flag this before relying on their results. If the step crashes at completion, check the stack trace for `NoSuchMethodError` before repeating it.
- The forward and strafe velocity and deceleration loops in `ForesightTuner.java` can drive at full power while waiting for a sensor threshold without a timeout or stop check. If still present, flag the risk and recommend adding stop checks and timeouts before running these steps. Never rely on the web page to stop a runaway test.

## Work from hardware to tracking

1. **Mecanum Tuner → `drivetrainConfig`.** Secure the chassis with wheels clear. Enter the four configured motor names. Each wheel runs at half power until stopped, in front-left, front-right, back-left, back-right order. Compare to the diagram and report Forward or Reversed. If a different wheel spins, stop and check names and ports with `hardware-config`. Reversing direction cannot fix a swapped port.
2. **Pinpoint Tuner → `localizerConfig`.** Confirm the actual device name and pod type. Only CUSTOM asks for a measured forward push in inches. Start each direction step stationary, push forward for X and left for Y, then stop each step. For offsets, rotate exactly 180° counterclockwise around the robot center without translation. Preserve the signed offsets in inches.
3. **Check the inputs to Foresight.** In Tests → Pose Test, push from zero heading. Forward should increase X, left should increase Y, and counterclockwise rotation should increase heading. Compare a measured distance with the reported inches and check for position drift during an in-place turn. Wrong scale suggests checking pod type or resolution. Rotation drift suggests checking offsets or pod contact. Driving Test uses gamepad 1's left stick for translation and right stick X for turning. Localization Test adds pose telemetry. Odometry Test drives forward, left and turns automatically, even though its running title says Localization Test.
4. **Foresight Tuner → `foresightConfig`.** Use the robot's confirmed drivetrain and Pinpoint configs. The first distance is in inches. Compare the measured forward and strafe maximum speeds before choosing a positive deceleration trigger in inches/second below both. The default 30 may be unreachable. Record deceleration in inches/second², heading braking and gain, forward and lateral braking, then translation and feedforward results. Braking distance is clamped to at least 15 inches. Reject nonfinite results or runs with slipping, collisions or lost pose. Never invent coefficients.
5. **Tests.** Check Hold for drift or oscillation. Line, Curve and Interpolation repeat until stopped and reverse at `atParametricEnd()`, before settling is guaranteed. Line goes to (48, 0) and both curves to (48, 48) in inches. Compare physical marks and reported pose across repeats. If pose disagrees with the marks, revisit localization before changing gains.

## Save and verify

Save each generated Java block and compare it with the matching field in `Constants.java`. The web results do not edit source. Apply only requested changes, preserving unrelated fields, and run `:TeamCode:assembleDebug` after Java edits. Confirm the updated build is actually on the robot before dependent steps. Foresight consumes the first two configs and follower tests use all three. Report measured values with units, the running revision if known, and what still needs a physical check.
