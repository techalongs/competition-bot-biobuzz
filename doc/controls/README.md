# Gamepad cheat sheet

What every button does in the **Two Controller TeleOp** program, one page per gamepad.

- [Page 1: Driver (gamepad 1)](two-controller-cheatsheet-page1-driver.png)
- [Page 2: Operator (gamepad 2)](two-controller-cheatsheet-page2-operator.png)
- [Both pages as a PDF, for printing](two-controller-cheatsheet.pdf) (US Letter, landscape)
- [The same wording as text](two-controller-cheatsheet.md), for reading on GitHub or searching

## It updates itself

When a change to the button code (in `TwoController.java`, `Robot.java` or a subsystem) is pushed to **master**, **eleanor** or **anna**, a GitHub workflow asks Claude to read the change and update the sheet, then redraws it and commits the new version to the same branch. It usually takes a few minutes. Print a fresh copy after that; the footer of each page shows which commit it was made from.

Each of those branches has its own sheet, matching the code on that branch, so make sure you print from the branch that is on the robot. Changes on any other branch don't update a sheet until they're merged into one of the three. To add a branch, list it in the two places marked in `.github/workflows/controls-cheatsheet.yml`.

The workflow only runs on a branch that already contains it and `doc/controls/generator`, so merge those in first.

When two of these branches are merged, the sheet files can conflict. Keep either side's copies; the workflow rechecks the sheet against the merged code and redraws it after the merge is pushed.

If the update fails, the old sheet stays as it was and GitHub opens an issue called **Controls cheat sheet needs attention (branch name)** with a link to the failed run. The next run on that branch that works closes it.

## Fixing the wording yourself

All the words on the sheet are in [`cheatsheet.json`](cheatsheet.json). Edit it and push to master, eleanor or anna; the workflow redraws the sheet without asking Claude. Next time the button code changes, Claude starts from your wording and keeps whatever is still correct.

For each button there is:

- `button`: which button (`cross`, `circle`, `square`, `triangle`, `dpad_up`, `L1`, `R2`, `options`, `left_stick` and so on; the full list is in `generator/render.py`)
- `title`: a few words, such as "Intake reverse"
- `tag`: `toggle` (press to start, press again to stop), `hold` (works only while held) or `none`
- `lines`: one to three short lines of description
- `place`: `auto`, or `top`, `left` or `right` to move a callout that doesn't fit

To check your edit before pushing, run `python doc/controls/generator/render.py --check`. It lists anything that won't fit, such as a line that is too long.

## How it works

- `generator/render.py` lays out and draws the sheet from `cheatsheet.json`: the HTML page, the PDF (through Chrome), the PNGs (through poppler's `pdftoppm`) and the text version (`two-controller-cheatsheet.md`). It places every callout and line by itself and refuses to write anything that doesn't fit.
- `generator/update.py` sends the button code, the code changes and the current sheet to Claude (model `claude-opus-5-5`), checks Claude's answer with `render.py`, sends back anything that doesn't fit, and shows Claude the drawn pages for a final check. A typical run costs well under a dollar in API credit.
- `generator/prompt.md` holds Claude's instructions: how to read the bindings, and how to write for the drive team.
- `.github/workflows/controls-cheatsheet.yml` runs both on GitHub. It needs the repository secret `ANTHROPIC_API_KEY`.

To run it on your own computer: `pip install -r doc/controls/generator/requirements.txt`, have Google Chrome and poppler installed (`brew install poppler` on a Mac), then:

```bash
python doc/controls/generator/render.py              # redraw the sheet from cheatsheet.json
ANTHROPIC_API_KEY=... python doc/controls/generator/update.py --force   # ask Claude to recheck it
```

Fonts: Barlow and Barlow Condensed, under the SIL Open Font License ([`fonts/OFL.txt`](fonts/OFL.txt)).
