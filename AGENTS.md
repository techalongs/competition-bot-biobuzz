Before starting any task, read and follow the project instructions in [CLAUDE.md](./CLAUDE.md).

## Codex

As the main agent, delegate matching work to the project subagents described in CLAUDE.md. Use `ftc-java-expert` for robot programming, `ftc-rules-expert` for rules and strategy, and `cad-drafter` for CAD and drawings. If a named role is unavailable, give a general subagent the corresponding `.claude/agents/<name>.md` to follow. Resume the same CAD agent when it needs input.

Use the project skills described in CLAUDE.md when they apply. If a skill is missing from Codex's skill list, read and follow `.claude/skills/<name>/SKILL.md` from the repository root. This also works on Windows when Git checks out `.agents/skills` as a text file.

For each project skill, replace `${CLAUDE_SKILL_DIR}` in commands with the absolute path of the directory containing its `SKILL.md`.
