# Gamepad cheat sheet

What every button does in the **Two Controller TeleOp** program, one page per gamepad.

- [Page 1: Driver (gamepad 1)](two-controller-cheatsheet-page1-driver.png)
- [Page 2: Operator (gamepad 2)](two-controller-cheatsheet-page2-operator.png)
- [Both pages as a PDF, for printing](two-controller-cheatsheet.pdf) (US Letter, landscape)

## It updates itself

When a change to the button code reaches **master** (in `TwoController.java`, `Robot.java` or a subsystem), a GitHub workflow asks Claude to read the change and update the sheet, then redraws it and commits the new version to master. It usually takes a few minutes. Print a fresh copy after that; the footer of each page shows which commit it was made from.

Changes on other branches don't update the sheet until they're merged into master.

If the update fails, the old sheet stays as it was and GitHub opens an issue called **Controls cheat sheet needs attention** with a link to the failed run. The next run that works closes it.

## Fixing the wording yourself

All the words on the sheet are in [`cheatsheet.json`](cheatsheet.json). Edit it and push to master; the workflow redraws the sheet without asking Claude. Next time the button code changes, Claude starts from your wording and keeps whatever is still correct.

For each button there is:

- `button`: which button (`cross`, `circle`, `square`, `triangle`, `dpad_up`, `L1`, `R2`, `options`, `left_stick` and so on; the full list is in `generator/render.py`)
- `title`: a few words, such as "Intake reverse"
- `tag`: `toggle` (press to start, press again to stop), `hold` (works only while held) or `none`
- `lines`: one to three short lines of description
- `place`: `auto`, or `top`, `left` or `right` to move a callout that doesn't fit

To check your edit before pushing, run `doc/controls/generator/render.py --check` (see [below](#running-it-on-your-own-computer) for what to install first). It lists anything that won't fit, such as a line that is too long.

## How it works

- `generator/render.py` lays out and draws the sheet from `cheatsheet.json`: the HTML page, the PDF (through Chrome) and the PNGs (through poppler's `pdftoppm`). It places every callout and line by itself and refuses to write anything that doesn't fit.
- `generator/update.py` sends the button code, the code changes and the current sheet to Claude (model `claude-opus-5-5`), checks Claude's answer with `render.py`, sends back anything that doesn't fit, and shows Claude the drawn pages for a final check. A typical run costs well under a dollar in API credit.
- `generator/prompt.md` holds Claude's instructions: how to read the bindings, and how to write for the drive team.
- `.github/workflows/controls-cheatsheet.yml` runs both on GitHub. It needs the repository secret `ANTHROPIC_API_KEY`.

## Running it on your own computer

Install [uv](https://docs.astral.sh/uv/getting-started/installation/), Google Chrome and poppler (`brew install uv poppler` on a Mac). Then run the scripts directly:

```bash
doc/controls/generator/render.py              # redraw the sheet from cheatsheet.json
ANTHROPIC_API_KEY=... doc/controls/generator/update.py --force   # ask Claude to recheck it
```

uv gets the right Python and the packages each script lists at its top, so there is nothing to `pip install`. On Windows, put `uv run` in front: `uv run doc/controls/generator/render.py`.

Fonts: Barlow and Barlow Condensed, under the SIL Open Font License ([`fonts/OFL.txt`](fonts/OFL.txt)).
