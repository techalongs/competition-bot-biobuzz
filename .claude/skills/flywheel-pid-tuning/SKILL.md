---
name: flywheel-pid-tuning
description: Tune the BIOBUZZ launcher from Panels traces. Use for flywheel PID or feedforward gains, hunting, spin-up overshoot, slow shot recovery, burst sag, or unexpected Launcher At Speed readings.
---

# Flywheel tuning

Read `doc/flywheel-tuning.md` and check the current `subsystems/Launcher.java`, `Robot.getTelemetry()` and `opmodes/TwoController.java` under TeamCode. Code wins if the notes differ. Use `mechanism-calc` for physical speed conversions or new setpoints.

## Get a baseline

Use the active `Two Controller TeleOp (PID)` workflow. Both legacy tuner OpModes are disabled and `PIDTuner` uses a different control mode. Leave them disabled. Never deploy, install or change live settings without an explicit request.

- Record current Panels values, target in encoder ticks/s, battery condition and what changed mechanically. Preserve the old settings for rollback.
- Graph `Launcher Target`, `Launcher Velocity`, `Launcher Power`, `Launcher At Speed` and `Loop Time (ms)` together in Panels. Use actual timestamps. The requested update interval does not guarantee evenly spaced samples.
- For a driver-run test, start unloaded with the robot secured and the launch area clear. Start also moves the turret, switcher, gate and kicker. Gamepad 2 right bumper toggles the launcher. Hold Options **before** tapping D-pad Up or Down to trim speed. D-pad alone runs mechanisms. Keep off the feeder trigger. Stop if velocity is missing, reversed or implausible, and check the encoder before tuning.
- Compare spin-up and steady running first. When the team is ready for controlled shots, mark single shots and then a repeatable burst on the trace. The feeder can run even when the speed flag is false.

## Identify which control branch ran

Compute signed error as target minus velocity for each sample while running. Check the **live** threshold and gains.

- Above `FULL_POWER_ERROR`, the launcher applies full power and resets the PI controller. Increasing I cannot correct a deficit in this branch. If power stays pinned, check achievable speed, battery, drag, load and encoder readings first.
- Otherwise it uses feedforward (`KS + KV × target` for a positive target) plus P and I, clamped to 0–1. Overspeed does not trigger the full-power branch. Clipping can also produce power 1. There is no active D term.
- Readiness uses absolute error within `AT_SPEED_TOLERANCE` continuously for `AT_SPEED_TIME`. Check both thresholds independently. A wheel can be inside the readiness band while still receiving full power. A sparse trace cannot prove what happened between samples.

## Choose one trial

| Observation | Next comparison |
|---|---|
| Steady bias across several speeds | Compare settled power against feedforward at each target under similar battery and load. A roughly constant residual suggests KS, a residual growing with speed suggests KV. Exclude saturation and transients. |
| Full-power pulses with no shots | Compare positive error peaks to the threshold. Check sensor jitter and stale bulk reads before trying a threshold above the measured noise. |
| Slow final approach or hunting inside the PI branch | Check feedforward first. Try a small KI increase for persistent slow creep or a decrease for slow oscillation. Check KP for rapid oscillation. |
| Overshoot on spin-up | Locate the transition out of full power. Check for a late transition or excess feedforward before blaming integral buildup. Check the I cap only if the PI phase supports it. |
| Sag between shots | Separate time at full power from time in PI. If recovery stalls near the threshold in PI, test a modest KP increase and watch for oscillation. |

Keep the target and load fixed between trials. Report peak overshoot, steady error, deepest shot dip and time to regain sustained readiness where the trace permits. Give one proposed change, its expected effect and when to revert. If data is missing, request the smallest useful trace instead of guessing gains.

Panels edits are temporary. Identify the exact `FLYWHEEL_*` field or `FULL_POWER_ERROR` to save in `Launcher.java` after repeatable improvement. `MAX_I_POWER` and the readiness settings are code-only. Preserve the conversion from I power to summed error in `applyPidGains()`. Edit source only when requested.
