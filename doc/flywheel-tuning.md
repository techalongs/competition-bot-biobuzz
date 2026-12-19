# Flywheel control and tuning

These notes were moved out of the comments in `Launcher.java`, `Robot.java`, and
`TwoController.java` (#41). They describe the code as of December 2026. If a number here
differs from the code, trust the code.

## How the controller works

`Launcher` runs the flywheel motor in raw power mode and works out the power itself in
`periodic()`, using SolversLib's `PIDFController`. `CommandScheduler.run()` calls `periodic()`
every loop.

We don't use `MotorEx`'s built-in velocity mode because it is effectively feedforward + P only.
Its I term is capped at 1 tick of summed error, and `MotorEx` gives no way to raise the cap. With
P alone, the flywheel settles below the target whenever the feedforward is a little short. Our own
I term closes that gap.

It is a hybrid controller:

- **More than `FULL_POWER_ERROR` below the target:** full power. This is the fastest way back after
  a shot or while spinning up. The I term is held at zero so it can't build up and then push the
  wheel past the target.
- **Otherwise:** feedforward plus PI.

```
error = target speed - measured speed
power = KS + KV * target                 (feedforward: the power we expect to need)
      + KP * error + KI * summed error   (PI: corrects whatever is left over)
```

Power is limited to between 0 and 1. It never goes negative, because that would drive the flywheel
backward to slow it down.

Starting the launcher clears the I term, but only if the flywheel isn't already running. Clearing
it on a running flywheel would make the speed sag until the term built back up. Stopping the
launcher cuts power and lets the wheel coast.

## Units

- Speeds are in encoder ticks per second. The motor has 28 ticks per turn, so 1120 ticks/s is
  2400 RPM.
- Gains are in motor power (0 to 1), the same units `FeedforwardTuner` measures, so no conversion
  is needed.

## Settings

The `public static` fields can be changed live in Panels, and the new gains take effect on the next
loop. Panels changes are not saved: copy good values back into `Launcher.java`. The fields marked
"code only" need a code change.

| Field | Value | What it does |
|---|---|---|
| `FLYWHEEL_KS` | 0.176040417 | Power to overcome friction. |
| `FLYWHEEL_KV` | 0.000328777 | Power per tick/s of target speed. |
| `FLYWHEEL_KP` | 0.001 | Power per tick/s of error. |
| `FLYWHEEL_KI` | 0.001 | Power per tick/s of error, for each second the error lasts. Closes the gap that P leaves. |
| `FULL_POWER_ERROR` | 40 ticks/s | How far below the target the flywheel must be to get full power. |
| `MAX_I_POWER` (code only) | 0.1 | The most power the I term may add or remove. |
| `MAX_SHOOT_VELOCITY` | 2300 ticks/s | Highest target the speed buttons allow. Full power tops out near 2500, so this leaves some power spare to recover after a shot. |
| `SHOOT_VELOCITY_STEP` | 10 ticks/s | Change per Options + D-pad Up/Down press. |
| `AT_SPEED_TOLERANCE` (code only) | 50 ticks/s | How close to the target counts as at speed (about 4.5% of 1120). |
| `AT_SPEED_TIME` (code only) | 0.1 s | How long the speed must stay within the tolerance. |

## Tuning on the robot

`FLYWHEEL_KP`, `FLYWHEEL_KI`, and `FULL_POWER_ERROR` were marked as still needing tuning on the
robot when these notes were moved here.

- **Speed creeps up to the target too slowly:** double `FLYWHEEL_KI`.
- **Speed hunts around the target:** halve `FLYWHEEL_KI`.
- **Speed overshoots when it first reaches the target:** the I term also builds up during spin-up,
  so a bigger `MAX_I_POWER` means more overshoot. Try lowering it.
- **Full power kicks in by itself at a steady speed:** `FULL_POWER_ERROR` is too low. Keep it above
  the speed reading's jitter, which is about 20 ticks/s on the graph.
- **Speed sags during a long burst:** the wheel tends to sit near the target minus
  `FULL_POWER_ERROR`, unless `FLYWHEEL_KP` is high enough to hold it closer. Tune the two together.

`PIDFController` limits the summed error in ticks, not the I term's power, so `applyPidGains()`
converts `MAX_I_POWER` by dividing it by `FLYWHEEL_KI`. The controller's default limit of 1 is far
too small to be useful here.

## At speed

"Launcher At Speed" in telemetry tells the operator when to fire. It is true once the flywheel has
stayed within `AT_SPEED_TOLERANCE` of the target for `AT_SPEED_TIME`, so a wheel passing through the
target on its way up doesn't count. A shot slows the flywheel, so it goes false after each one until
the wheel recovers.

It is only a guide. The feeder doesn't wait for it, so the operator can fire at any time.

## TwoController notes

- **Graphing in Panels:** telemetry goes to both the Driver Station and Panels. The Driver Station
  only updates every 250 ms, too slowly to show the speed dips during a burst. Panels' default of
  75 ms gives only about 3 points between shots 250 ms apart, so the OpMode sets it to 20 ms. Going
  faster than the loop makes no difference. The setting lasts until the Robot Controller app
  restarts, so `stop()` puts the old value back for other OpModes.
- **Bulk reads:** one read per hub per loop returns all encoder, velocity, digital, and analog
  values. In `MANUAL` mode they stay cached until `clearBulkCache()`, which must run first in
  `loop()` so that each loop reads fresh values.
- **D-pad Up/Down on gamepad 2:** alone, they run mechanisms only while held. With Options held,
  they change the launcher speed instead. Options is checked once, when the D-pad is pressed, so
  releasing the buttons in either order does nothing extra.
- **Triggers:** a trigger counts as pressed above 0.5 and as released only below 0.2, so a
  half-squeezed trigger hovering near one value can't make a mechanism flicker on and off.

## Robot hold commands

`loadAndSpinUp()` runs the intake and transfer forward and spins up the launcher. `ejectAll()` runs
the transfer, intake, and feeder backward. Both run until cancelled, so bind them with `whenHeld`.

On release, each mechanism goes back to what it was doing before. For example, a launcher started
with its own button keeps spinning. If another button changed a mechanism in the meantime, that
mechanism is left as it is.
