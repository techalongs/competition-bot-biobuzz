# Using AI on the Techalongs BIOBUZZ robot

Open the `competition-bot-biobuzz` folder in Claude Code or Codex. You should see `TeamCode`, `doc` and [CLAUDE.md](../../CLAUDE.md) at the top level. Both tools use that file for our team conventions. [AGENTS.md](../../AGENTS.md) tells Codex how to find the same instructions and skills.

## Try this first, without a robot

An **OpMode** is a program you select on the Driver Station. This exercise uses the code for **Two Controller TeleOp (PID)**. Paste this into the AI chat.

> I’m learning Java. In TwoController, what happens when the operator squeezes and releases R2? Trace it from gamepad 2 to the feeder servos. Show me the files and methods, then quiz me. Don’t edit files or connect to the robot.

Now predict what happens if the trigger reading goes from **0 → 0.7 → 0.3 → 0.1**. At which reading does the feeder stop?

<details>
<summary>Check your prediction</summary>

Assuming no other buttons are pressed, the feeder starts at 0.7, keeps running at 0.3 and stops at 0.1. The trigger counts as pressed above 0.5 and released below 0.2. Between those values it remembers its previous state. That keeps a slightly shaky finger from switching the feeder on and off.

1. Find `RIGHT_TRIGGER` and `triggerPressed` in [TwoController.java](../../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/opmodes/TwoController.java).
2. Follow `startFeeder()` and `stopFeeder()` in [Robot.java](../../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/Robot.java).
3. Find where [Feeder.java](../../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/subsystems/Feeder.java) sends power to both servos.

Try the same exercise with R1. Use the [gamepad cheat sheet](../controls/controls.md) to check how a toggle differs from a hold.

</details>

## Get help with your task

A **skill** is a set of instructions for a particular task. You can ask in plain English or name the skill in chat. For example, try either of these shortcuts.

- [Claude Code](https://code.claude.com/docs/en/skills) — `/ftc-code-review Review my changes to TwoController. Don’t edit anything.`
- [Codex CLI or IDE extension](https://learn.chatgpt.com/docs/build-skills) — `$ftc-code-review Review my changes to TwoController. Don’t edit anything.`

If a shortcut is missing, try “Read and follow `.claude/skills/ftc-code-review/SKILL.md` for this review.” Swap in any skill name below. This also works on Windows when Git doesn’t create the skills folder link.

| Skill | A question you can copy |
|---|---|
| [ftc-code-review](../../.claude/skills/ftc-code-review/SKILL.md) | Review my changes. Could two buttons run the same mechanism? Show me a sequence that would cause trouble. |
| [hardware-config](../../.claude/skills/hardware-config/SKILL.md) | Testing OpMode fails during Init. Compare this configuration screenshot with QuickTest.java. Which names and device types should I check? |
| [robot-log-diagnosis](../../.claude/skills/robot-log-diagnosis/SKILL.md) | Two Controller stopped at 2:14 pm. Use only this saved log. Which error came first, and where in our code should I look? |
| [mechanism-calc](../../.claude/skills/mechanism-calc/SKILL.md) | A 20-tooth gear on a goBILDA 1620 RPM motor drives a 40-tooth gear. What happens to speed and torque? Show your assumptions. |
| [flywheel-pid-tuning](../../.claude/skills/flywheel-pid-tuning/SKILL.md) | Here’s my Panels graph of target, velocity and power. Why does the flywheel slow down between shots? What should I measure before changing gains? |
| [pedro-tuning](../../.claude/skills/pedro-tuning/SKILL.md) | I pushed the robot forward 24 inches and Pinpoint reported 21. What should I check before tuning the drive motors? Don’t start a test. |
| [ftc-docs-refresh](../../.claude/skills/ftc-docs-refresh/SKILL.md) | Refresh our local Competition Manual and Team Q&A after Thursday’s update. Show me which files changed. |

Attach the screenshot, log or graph when a prompt refers to one. Keep raw robot logs out of Git. The last example downloads and updates files.

## Ask a specialist

An **agent** is an AI helper with a specialty. For a rules question, ask the **ftc-rules-expert** to cite the rule number and any relevant Q&A. Check the citation in the [manual](../ftc-rules/manual/README.md) or [Team Q&A](../ftc-rules/ftc-qa.md). If the manual text and official PDF disagree, use the PDF.

Ask **ftc-java-expert** to walk through robot code, or **cad-drafter** to design a part. For CAD, include a sketch, dimensions, units and how the part attaches.

## From an idea to a robot test

1. **Describe what you saw.** Include the OpMode, button sequence, expected result and actual result. Include units with measurements. Remove passwords, keys and personal details from screenshots and logs.
2. **Ask for a small change.** Try “Explain the cause first. Suggest the smallest fix in TeamCode. Wait for me before editing.” Check that you can explain the fix to a teammate.
3. **Read the changes.** Ask “Show me the diff and explain each change. What happens on release, on Stop, and the next time we press Start?” A diff shows the lines that changed.
4. **Build on your laptop.** Ask “Build TeamCode with assembleDebug only. Don’t deploy or install.” Or run the command below in a terminal from the project folder.

| Terminal | Build command |
|---|---|
| macOS or Linux | `./gradlew :TeamCode:assembleDebug` |
| Windows PowerShell | `.\gradlew.bat :TeamCode:assembleDebug` |

**A successful build means the code compiled.** It can’t tell you whether a motor turns the right way or a limit switch stops the lifter.

**Deploying can move the robot.** Both Android Studio configurations, `Sloth-Run` and `TeamCode-No-Sloth`, restart the Robot Controller app. Only request a deployment when the drive team is ready, everyone is clear and someone can stop the robot. In Two Controller, pressing Start can move the turret, switcher, gate and kicker before you touch a button.

Before a driver test, agree on what should happen and what would make you stop. Afterward, record the result and any readings. If the robot behaves differently from the AI’s prediction, bring that observation back to the chat.
