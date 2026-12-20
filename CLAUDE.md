# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

FTC (FIRST Tech Challenge) robot code for the 2026–2027 **BIOBUZZ** season, built on the official FTC SDK 12.0 (`FtcRobotController` fork). The output is an Android APK that runs on a REV Control Hub / Robot Controller phone.

- **All team code lives in `TeamCode/`** (`org.firstinspires.ftc.teamcode`). Treat `FtcRobotController/` as upstream SDK — don't edit it. Its `external/samples/` folder is a useful reference for SDK APIs (vision, IMU, sensors).
- Java source/target compatibility is **Java 8** (`build.common.gradle`) — no `var`, records, switch expressions, or Java 9+ APIs. The Control Hub runs Android 7.1 (minSdk 24) without desugaring, so `java.time` and Java 9+ library calls (`List.of`, `Map.of`, …) compile but crash on the robot.
- Hardware names passed to constructors (e.g. `"frontLeft"`, `"imu"`, `"flywheel"`, `"camera"`) must match the robot configuration on the Control Hub.

## Build & deploy

```bash
./gradlew :TeamCode:assembleDebug     # compile/build the APK
./gradlew :TeamCode:deploySloth       # hot-deploy TeamCode to a connected robot via Sloth (no full APK reinstall)
./gradlew :TeamCode:removeSlothRemote :TeamCode:installDebug  # full install (remove Sloth-loaded code first)
```

Android Studio run configurations in `.run/`:
- **Sloth-Run** — runs `:TeamCode:deploySloth` (fast iteration).
- **TeamCode-No-Sloth** — normal Android app install; runs `removeSlothRemote` first.

Sloth hot-reloads only classes under `org.firstinspires.ftc.teamcode`. After changing dependencies or anything outside that package, do a full install instead.

Deploy and install tasks restart the Robot Controller app and can make the robot move. Don't run them unless explicitly asked. `assembleDebug` is always safe.

The robot code has no unit tests or lint configuration. A green build only proves the code compiles; behavior is verified on the robot. (The helper scripts under `.claude/skills/` have their own offline tests; see each skill's `SKILL.md`.)

## Dependencies

- FTC SDK artifacts and Pedro Pathing are declared in `build.dependencies.gradle`; SolversLib, Sloth, and Panels in `TeamCode/build.gradle`.
- Extra Maven repo: `https://repo.dairy.foundation/releases` (Sloth/Panels/Dairy).
- **SolversLib** (`com.seattlesolvers.solverslib`, FTCLib fork) provides the command framework (`CommandScheduler`, `InstantCommand`, `ConditionalCommand`), `GamepadEx`, `MotorEx`, `MecanumDrive`, and `GyroEx`.
- **Pedro Pathing** (`com.pedropathing`) for path following/autonomous; **Sloth** (`dev.frozenmilk`) for hot code loading; **Panels** (`com.bylazar`) for dashboard telemetry.

## Architecture

```
opmodes/  (TeleOp/Auto OpModes)  ──>  Robot  ──>  subsystems/  ──>  hardware/
```

- **`Robot`** is the facade that OpModes talk to. It constructs every subsystem with hardware-map names and exposes robot actions as SolversLib `Command`s (`startIntake()`, `increaseLauncherSpeed()`, …) plus state queries (`getIntakeState()`, `isLauncherActive()`) and a `getTelemetry()` that appends subsystem data.
- **`subsystems/`** extend SolversLib `SubsystemBase` (except `Transfer`, a plain class) and wrap motors and servos: `Drivetrain` (mecanum, robot- or field-centric via `DriveState`), `Intake`, `Feeder`, `Transfer`, `Lifter` (lifter, kicker, and gate, with limit switches), and `Launcher` (flywheel velocity control in `periodic()`, turret, and pollen/nectar switcher; its camera is commented out).
- **`hardware/`** contains custom device wrappers: `NewIMU` (a `GyroEx` over the SDK `IMU`, heading in degrees with offset/invert), `LED`, `LimitSwitch`, `REVColorSensor`, and `LogitechCamera` (`VisionPortal` + `AprilTagProcessor` using the current-game tag library; its constructor busy-waits until the camera is streaming).
- **OpModes** (e.g. `OneController`) build a `Robot`, bind gamepad buttons to `Robot` commands with `GamepadEx` in `init()`, and in `loop()` must call `CommandScheduler.getInstance().run()` and `driver.readButtons()` before driving. Controls use PS4 button names (`SQUARE`, `TRIANGLE`, `CIRCLE`, `TOUCHPAD`).
- **`pedro/`** is Pedro Pathing **3** setup (a rewrite; Pedro 2 APIs such as `BezierLine`, `PathChain`, and `followPath` no longer exist): `Constants.create(HardwareMap)` returns the configured `Follower` (Pinpoint localizer, mecanum drivetrain, Foresight), and `pedro/procedures/` holds Pedro's auto-tuning procedures (drivetrain, localizer — Pinpoint, OTOS, OctoQuad, two/three-wheel — and Foresight tuners, plus a `Tests` procedure). These are largely library-provided code; modify carefully. `pedro/Tuning.java` registers the mecanum, Pinpoint, and Foresight tuners and the tests with `@Tuner`.

## Code style

These rules apply to all code Claude writes or reviews here.

- **Minimal comments.** Write none by default, and put units and meaning in names (`shootVelTicksPerSec`). The exception: a single-line `//` comment where the code needs context that names can't give, such as a hardware quirk or the button label above a gamepad binding. Never write multi-line comments, Javadoc, or `TODO`s. Explanations, rule citations, and open questions go in your reply, not the code. Leave existing comments alone unless asked to remove them, but if your change makes one wrong, correct it.
- **Keep it minimal.** Write the least code that does the job. No speculative options, helpers, or abstractions.
- **Offer a better way, don't impose it.** Write the simple version first. If you are confident another approach is definitely better, explain why in your reply and ask whether to switch. The user decides.
- **Don't refactor** existing code unless explicitly told to.
- **Match Eleanor's style.** Use `Drivetrain`, `LED`, `LimitSwitch`, and `OneController` as references: short methods, `private final` hardware fields, hardware names passed into constructors, enums that carry their power or position value, and one-line `Robot` methods that return a `Command`. Where a reference file has more comments than this allows, the comment rule wins.
- **Follow the existing design patterns in `TeamCode`.** If one looks like an anti-pattern, explain why in your reply and change nothing unless told to.
- **In code reviews, warn about code that breaks these rules**, including unneeded or multi-line comments.

## Project subagents (`.claude/agents/`)

- **`ftc-java-expert`**: writes, reviews, and debugs robot code; also handles Gradle and adb. It reads this file first and follows it over its own prompt, so keep the architecture and build notes here accurate.
- **`ftc-rules-expert`**: answers Competition Manual, scoring, legality, and strategy questions with rule citations. It is read-only and checks the local copies in `doc/ftc-rules/` before the web. Get rule-dependent values (point values, time limits, field coordinates, legal hardware) from it instead of from memory. When one goes into code, make it a named constant and cite the rule in your reply, not in a comment.
- **`cad-drafter`**: builds parametric CAD and engineering drawings. If it returns `STATUS: NEEDS_INPUT`, resume the same agent with `SendMessage`, because a new instance loses its context.

## Project skills (`.claude/skills/`)

- **`ftc-code-review`** reviews TeamCode changes for robot behavior, command conflicts, Android compatibility and team style.
- **`hardware-config`** traces hardware lookups by OpMode and compares the required names and types with a Control Hub configuration.
- **`pedro-tuning`** guides Pedro Pathing 3 AutoTune for mecanum, Pinpoint and Foresight and checks tracking against measured motion.
- **`flywheel-pid-tuning`** uses Panels traces to diagnose launcher speed, tune feedforward and PI, and verify recovery between shots.
- **`robot-log-diagnosis`**: pulls robot logs over adb and traces a crash, hang, disconnect, brownout, or slow loop to the line of team code. Single-file Java scripts run with `java`.
- **`mechanism-calc`**: gear ratios, flywheel speed and range, motor torque and current margin, and encoder velocity setpoints, from a tested calculator instead of mental arithmetic. Single-file Java run with `java`.
- **`ftc-docs-refresh`**: refreshes the local copies of official FTC documents in `doc/ftc-rules/` (the Team Q&A and the Competition Manual). Written in Python: the Q&A script needs Python 3.9+, the manual script 3.13+, standard library only. Run it after each Thursday Team Update or when `ftc-rules-expert` reports a copy is missing or behind.

## Gamepad cheat sheet (`doc/controls/`)

A printable sheet of the `TwoController` button bindings for the drive team. The wording lives in `doc/controls/cheatsheet.json`; `doc/controls/generator/render.py` writes the text version (`doc/controls/controls.md`, kept in git) and draws the PDF and page PNGs (`controls.pdf`, `controls-1.png`, `controls-2.png`) into `doc/controls/out`, which git ignores. It also draws a one-page sheet there (`controls-combined.pdf` and `.png`): both gamepads on one controller, gamepad 1 in blue and gamepad 2 in red, titles and tags only, made from the same JSON. Never edit those outputs by hand.

The `Controls cheat sheet` workflow (`.github/workflows/controls-cheatsheet.yml`) keeps the sheet current. It runs on pushes to `master`, `eleanor`, or `anna` that change `TwoController.java`, `Robot.java`, or a subsystem (each branch keeps its own sheet, committed back to that branch), uses Claude through the Anthropic API (`generator/update.py`, secret `ANTHROPIC_API_KEY`) to update `cheatsheet.json`, redraws the sheet, commits `cheatsheet.json` and `controls.md`, and uploads the PDFs and PNGs to the public S3 bucket next to that branch's `latest.apk` (`<repo>/builds/<branch>/`; links in `doc/controls/README.md`). When you change bindings, you don't need to touch the sheet; to fix wording, edit `cheatsheet.json`. The generator scripts are uv scripts: run them directly (`doc/controls/generator/render.py --check`) and uv supplies Python 3.13+ and the packages listed in each script's header. They also need Chrome and poppler; see `doc/controls/README.md`.

## Rules documents (`doc/ftc-rules/`)

- `ftc-qa.md`: every official Q&A question and answer, with links.
- `manual/`: the Competition Manual as one Markdown file per section plus `images/`; `manual/README.md` gives the manual version (for example TU09) and the section index.
- `competition-manual-<version>.pdf`: the official PDF, kept out of git by `.gitignore`. It outranks the Markdown copy.

These files are generated by `ftc-docs-refresh`. Don't edit them by hand (the next refresh replaces them, figures included); commit them after a refresh so the team and agents share the same copies, and use `git diff` to see what a Team Update changed.
