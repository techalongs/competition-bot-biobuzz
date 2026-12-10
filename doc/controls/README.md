# Gamepad cheat sheet

What every button does in the **Two Controller TeleOp** program.

There are two sheets:

- **The full sheet**: one page per gamepad, with a short description of what each button does.
- **The one-page sheet**: both gamepads on a single controller, the Driver's controls in blue and the Operator's in red. It only names what each button is for. Every entry also carries its gamepad number, so it still reads when printed in black and white.

Each branch has its own sheets, matching the code on that branch. Use the ones for the branch that is on the robot. The PDFs are for printing (US Letter, landscape).

| Branch | Full sheet (PDF) | Page 1: Driver (gamepad 1) | Page 2: Operator (gamepad 2) | One-page sheet (PDF) | One-page sheet (image) |
|---|---|---|---|---|---|
| `master` | [controls.pdf](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/master/controls.pdf) | [controls-1.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/master/controls-1.png) | [controls-2.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/master/controls-2.png) | [controls-combined.pdf](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/master/controls-combined.pdf) | [controls-combined.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/master/controls-combined.png) |
| `eleanor` | [controls.pdf](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/eleanor/controls.pdf) | [controls-1.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/eleanor/controls-1.png) | [controls-2.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/eleanor/controls-2.png) | [controls-combined.pdf](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/eleanor/controls-combined.pdf) | [controls-combined.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/eleanor/controls-combined.png) |
| `anna` | [controls.pdf](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/anna/controls.pdf) | [controls-1.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/anna/controls-1.png) | [controls-2.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/anna/controls-2.png) | [controls-combined.pdf](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/anna/controls-combined.pdf) | [controls-combined.png](https://techalongs-artifacts.s3.us-east-1.amazonaws.com/competition-bot-biobuzz/builds/anna/controls-combined.png) |

These links always show the newest sheets for the branch. A link doesn't work until the workflow below has run on that branch at least once.

The same wording as text, for reading on GitHub or searching: [`controls.md`](controls.md) (this branch's copy).

The PDF and images are not kept in git. They are published to the team's public file store, next to each branch's `latest.apk`, so merging branches doesn't cause conflicts in files nobody can merge by hand.

## It updates itself

When a change to the button code (in `TwoController.java`, `Robot.java` or a subsystem) is pushed to **master**, **eleanor** or **anna**, a GitHub workflow asks Claude to read the change and update the sheet, then redraws it, publishes the new PDF and images at the links above, and commits the new wording (`cheatsheet.json` and `controls.md`) to the same branch. It usually takes a few minutes. Print a fresh copy after that; the footer of each page shows which commit it was made from.

Changes on any other branch don't update a sheet until they're merged into one of the three. To add a branch, list it in the two places marked in `.github/workflows/controls-cheatsheet.yml` and add a row to the table above.

The workflow only runs on a branch that already contains it and `doc/controls/generator`, so merge those in first.

When two of these branches are merged, `cheatsheet.json` and `controls.md` can conflict. Keep either side's copies; the workflow rechecks the sheet against the merged code and redraws it after the merge is pushed.

If the update fails, GitHub opens an issue called **Controls cheat sheet needs attention (branch name)** with a link to the failed run. The next run on that branch that works closes it.

## Fixing the wording yourself

All the words on the sheet are in [`cheatsheet.json`](cheatsheet.json). Edit it and push to master, eleanor or anna; the workflow redraws and publishes the sheet without asking Claude. Next time the button code changes, Claude starts from your wording and keeps whatever is still correct.

For each button there is:

- `button`: which button (`cross`, `circle`, `square`, `triangle`, `dpad_up`, `L1`, `R2`, `options`, `left_stick` and so on; the full list is in `generator/render.py`)
- `title`: a few words, such as "Intake reverse"
- `tag`: `toggle` (press to start, press again to stop), `hold` (works only while held) or `none`
- `lines`: one to three short lines of description
- `place`: `auto`, or `top`, `left` or `right` to move a callout that doesn't fit

To check your edit before pushing, run `doc/controls/generator/render.py --check` (see [below](#running-it-on-your-own-computer) for what to install first). It lists anything that won't fit, such as a line that is too long.

## How it works

- `generator/render.py` lays out and draws the sheet from `cheatsheet.json`: the HTML page, the PDF (through Chrome), the PNGs (through poppler's `pdftoppm`) and the text version (`controls.md`). It also draws the one-page sheet (`controls-combined.pdf` and `.png`) from the same wording, so that sheet has nothing of its own to edit. The drawn files go to `doc/controls/out`, which git ignores. It places every callout and line by itself and refuses to write anything that doesn't fit.
- `generator/update.py` sends the button code, the code changes and the current sheet to Claude (model `claude-opus-5-5`), checks Claude's answer with `render.py`, sends back anything that doesn't fit, and shows Claude the drawn pages for a final check. A typical run costs well under a dollar in API credit.
- `generator/prompt.md` holds Claude's instructions: how to read the bindings, and how to write for the drive team.
- `.github/workflows/controls-cheatsheet.yml` runs both on GitHub and uploads `controls.pdf`, `controls-1.png`, `controls-2.png`, `controls-combined.pdf` and `controls-combined.png`. It needs the repository secret `ANTHROPIC_API_KEY`, plus the S3 secrets and variables the APK build already uses.

## Running it on your own computer

Install [uv](https://docs.astral.sh/uv/getting-started/installation/), Google Chrome and poppler (`brew install uv poppler` on a Mac). Then run the scripts directly:

```bash
doc/controls/generator/render.py              # redraw the sheet from cheatsheet.json, into doc/controls/out
ANTHROPIC_API_KEY=... doc/controls/generator/update.py --force   # ask Claude to recheck it
```

uv gets the right Python and the packages each script lists at its top, so there is nothing to `pip install`. On Windows, put `uv run` in front: `uv run doc/controls/generator/render.py`.

Fonts: Barlow and Barlow Condensed, under the SIL Open Font License ([`fonts/OFL.txt`](fonts/OFL.txt)).
