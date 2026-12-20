---
name: hardware-config
description: Trace FTC hardware names and device types required by an OpMode. Compare TeamCode with a Control Hub configuration XML, screenshots or device list, or diagnose a hardwareMap initialization failure.
---

# Check the robot configuration

Work from the selected OpMode in `TeamCode/src/main/java/org/firstinspires/ftc/teamcode`. For a general audit, group requirements by OpMode. For an init failure, start with the exact exception, requested type and first team stack frame. Use `robot-log-diagnosis` if the failure needs tracing from logs.

## Build the expected list

1. Follow `init()` and reachable constructors. Resolve arguments by position from `Robot.java` through `subsystems/` into `hardware/` or the SDK lookup. Include devices initialized even if the driver never presses their button. Record the lookup site and the caller supplying the name.
2. Check direct lookups and configuration objects outside Robot. Trace `Constants.create()` in `pedro/Constants.java` for the four drive motors and Pinpoint. Check the procedure actually registered in `pedro/Tuning.java` for tuners. `QuickTest` has its own list. A TeleOp using Robot alone does not inherit every autonomous requirement.
3. Resolve the device type behind each wrapper. For example, `lifterLifter` uses a continuous rotation servo, `lifterKicker` a positional servo and the two `LimitSwitch` instances request `TouchSensor`. Check current code before applying examples. A motor model passed to a wrapper does not establish the physical wiring.
4. Exclude commented code, unused parameters and disabled OpModes unless investigating them. The `webcam` argument alone creates no lookup while the launcher camera is commented out. Group repeated compatible uses by name and retain all callers. Flag incompatible expectations separately.

## Compare with the active configuration

Use the supplied active configuration or a clearly identified export. If none is available, provide the expected list and request the selected configuration name and relevant device pages or XML. Do not label unseen devices missing. A partial screenshot can only confirm visible entries.

- For XML, read the device name and type in its enclosing hub, module, port family and port or bus. Distinguish enabled devices from placeholders. For screenshots, preserve visible spelling and mark obscured fields unknown.
- Match exact names first. Show case, spacing or spelling differences side by side. Check whether each configured type supports the requested SDK interface. Verify unfamiliar XML tags against the pinned SDK before calling a mismatch.
- Investigate duplicate names and conflicting port assignments within the same hub and port family. Different modules and port families can reuse port numbers. Keep I²C bus and address distinct. Compare physical wiring only with a supplied wiring record or observation.
- Report init blockers first, then ambiguous entries and devices unused by this OpMode. Give expected name and type, observed name and type, hub/port if known, Java file and line, and the smallest correction or check. Don't suggest removing a device just because one OpMode skips it.

Keep the audit read-only. Never rewrite a hub configuration, rename devices in code or deploy as part of the comparison. For a requested fix, check every other caller of that name before changing it.
