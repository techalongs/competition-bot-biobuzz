---
name: ftc-code-review
description: Review a TeamCode change, PR, OpMode or subsystem for FTC robot regressions, Java 8 and Control Hub compatibility, command conflicts, unsafe motion, and team style. Use when a review or audit is requested.
---

# FTC code review

Follow `CLAUDE.md` and the review guidance in `.claude/agents/ftc-java-expert.md`. Review without editing unless fixes were requested. Keep the review focused on the requested change or behavior.

## Establish the scope

For a PR, compare the head with its merge base against the actual target branch. For working changes, inspect staged, unstaged and relevant untracked files. For a named component, trace its active callers. Read surrounding code and distinguish introduced regressions from existing issues. Confirm versions in `build.common.gradle`, `build.dependencies.gradle` and `TeamCode/build.gradle` before judging an API.

## Walk the robot through the change

Trace the affected path from OpMode to Robot, subsystem and hardware. For each risk, find the concrete input sequence and the resulting actuator or telemetry state.

- **Initialization and restart.** Check hardware names and types, motor directions, servo ranges, sensor polarity and units. Inspect any motion before Start. Look for waits that can block init or ignore Stop. Check what survives a stop and a second OpMode in the same process.
- **Loop timing.** In manual bulk caching mode, clear every hub before the first sensor read of each loop. Check scheduler execution, button reads for each bound controller, drive order and stale telemetry. Look for sleeps, busy waits and heavy work in the control loop.
- **Commands.** Distinguish constructing a command from scheduling it. Trace press, hold, release, cancellation and two buttons using the same mechanism. Check whether a condition is sampled at binding or execution. Verify actual requirements before assuming mutual exclusion. An InstantCommand can finish while its motor keeps running. Check end behavior, interlocks and limit switches on every path.
- **Autonomous.** Check start pose and units, when the path is scheduled, follower updates, scheduler runs, termination and Stop. Compare with `opmodes/autos/CornerBasicAuto.java`. Verify Pedro 3 calls against the pinned artifact. For tuner behavior use `pedro-tuning`.
- **Compatibility.** Check Java 8 syntax separately from Android API 24 availability. A build can accept calls such as `List.of` or `java.time` that fail on the hub. Inspect the pinned SDK or library when behavior depends on an overload or version.
- **Team conventions.** Check SDK boundaries, unnecessary refactors, naming, units and comment rules. Flag new unnecessary or multi-line comments. Keep style findings separate from behavior.

Use `hardware-config` for configuration discrepancies and `flywheel-pid-tuning` for control traces. Route rule-dependent claims to `ftc-rules-expert` and include the rule citation.

## Report

Lead with findings in severity order. Group them by crash or misbehavior, rules or safety, correctness risk, maintainability and style. Identify empty groups briefly. For each finding give a file and line, trigger, observed or predicted robot behavior, smallest fix and a way to verify it. Mark uncertain facts explicitly.

When compilation is relevant, run `./gradlew :TeamCode:assembleDebug` or `gradlew.bat :TeamCode:assembleDebug` on Windows. State what was checked and which behaviors still need a driver test. Never deploy or install for a review. If no defects were found, say so and identify any remaining test gaps.
