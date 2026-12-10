#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.13"
# dependencies = [
#     "anthropic==2.17.0",
#     # for render.py, imported below; keep in step with its list
#     "fonttools==4.69.1",
#     "brotli==1.2.1",
# ]
# ///
"""Keeps doc/controls/cheatsheet.json in step with the robot code, using Claude.

    doc/controls/generator/update.py            # ask Claude only if the control code changed
    doc/controls/generator/update.py --force    # ask even if it didn't
    doc/controls/generator/update.py --dry-run  # show what would be sent, without calling the API

It compares the control code (WATCHED below) with the commit the sheet was last checked
against (checked_commit in cheatsheet.json). If that changed, it sends Claude the code, the
diff and the current sheet; Claude returns the updated sheet as JSON. render.py checks that
everything fits and draws it; problems go back to Claude to fix, and Claude then looks at
the drawn pages once more before the result is accepted. cheatsheet.json is only written
when all of that succeeds, so a failed run leaves the old sheet in place.

Needs uv (which installs the packages listed above), ANTHROPIC_API_KEY, Chrome or Chromium,
and poppler (see render.py). Exit status 0 means the sheet matches the code (changed or
not); 1 means it failed and nothing was written.
"""
import argparse
import base64
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

import anthropic

import render

MODEL = 'claude-opus-5-5'
EFFORT = 'high'
MAX_CALLS = 6        # first draft, fixes for problems, and reviews of the drawn pages
MAX_REVIEWS = 2      # how many times Claude looks at the drawn pages
REVIEW_DPI = 100     # 1100 x 850 px per page
# Claude Opus 5.5 prices in $ per million tokens, for the cost estimate in the log
PRICE = {'input': 4.00, 'output': 20.00, 'cache_read': 0.20, 'cache_write': 5.00}

HERE = Path(__file__).resolve().parent
TEAMCODE = 'TeamCode/src/main/java/org/firstinspires/ftc/teamcode'
# Changes here make the sheet worth rechecking. Keep in step with the paths in
# .github/workflows/controls-cheatsheet.yml.
WATCHED = [f'{TEAMCODE}/opmodes/TwoController.java', f'{TEAMCODE}/Robot.java', f'{TEAMCODE}/subsystems']
# What Claude reads to understand the bindings.
CONTEXT = ['opmodes/TwoController.java', 'Robot.java', 'subsystems/*.java', 'hardware/*.java']
MAX_DIFF_CHARS = 80_000

GITHUB = bool(os.environ.get('GITHUB_ACTIONS'))
ROOT = Path(subprocess.run(['git', 'rev-parse', '--show-toplevel'], cwd=HERE, capture_output=True,
                           text=True, check=True).stdout.strip())


class Failure(Exception):
    pass


def git(*args):
    # Runs from the repository root, so the paths in WATCHED match.
    result = subprocess.run(['git', *args], cwd=ROOT, capture_output=True, text=True)
    if result.returncode:
        raise Failure(f'git {" ".join(args)} failed: {result.stderr.strip()}')
    return result.stdout


def commit_exists(sha):
    return bool(sha) and subprocess.run(['git', 'cat-file', '-e', f'{sha}^{{commit}}'], cwd=ROOT,
                                        capture_output=True).returncode == 0


def sheet_schema():
    control = {
        'type': 'object',
        'properties': {
            'button': {'type': 'string', 'enum': list(render.BUTTONS)},
            'title': {'type': 'string'},
            'tag': {'type': 'string', 'enum': ['toggle', 'hold', 'none']},
            'lines': {'type': 'array', 'items': {'type': 'string'}},
            'place': {'type': 'string', 'enum': ['auto', 'top', 'left', 'right']},
        },
        'required': ['button', 'title', 'tag', 'lines', 'place'],
        'additionalProperties': False,
    }
    page = {
        'type': 'object',
        'properties': {
            'gamepad': {'type': 'integer', 'enum': [1, 2]},
            'role': {'type': 'string'},
            'controls': {'type': 'array', 'items': control},
            'notes': {'type': 'array', 'items': {'type': 'string'}},
        },
        'required': ['gamepad', 'role', 'controls', 'notes'],
        'additionalProperties': False,
    }
    return {
        'type': 'object',
        'properties': {
            'change_summary': {'type': 'string'},
            'sheet': {
                'type': 'object',
                'properties': {'program': {'type': 'string'}, 'pages': {'type': 'array', 'items': page}},
                'required': ['program', 'pages'],
                'additionalProperties': False,
            },
        },
        'required': ['change_summary', 'sheet'],
        'additionalProperties': False,
    }


def sheet_of(content):
    return {'program': content['program'], 'pages': content['pages']}


def same(a, b):
    return json.dumps(a, sort_keys=True) == json.dumps(b, sort_keys=True)


def first_turn(repo, content, base, head):
    teamcode = repo / TEAMCODE
    files = []
    for pattern in CONTEXT:
        for path in sorted(teamcode.glob(pattern)):
            rel = path.relative_to(repo)
            files.append(f'<file path="{rel}">\n{path.read_text(encoding="utf-8")}\n</file>')
    code = f'<robot_code commit="{head[:7]}">\n' + '\n'.join(files) + '\n</robot_code>'
    sheet = ('<current_sheet>\n' + json.dumps(sheet_of(content), indent=2, ensure_ascii=False)
             + '\n</current_sheet>')
    if base:
        diff = git('diff', '--unified=6', base, head, '--', *WATCHED)
        log = git('log', '--format=%h %s', f'{base}..{head}', '--', *WATCHED)
        if len(diff) > MAX_DIFF_CHARS:
            changes = (f'<changes since="{base[:7]}">\nThe diff is too long to include '
                       f'({len(diff):,} characters). Compare the sheet with the code directly.\n</changes>')
        else:
            changes = (f'<changes since="{base[:7]}">\nCommits:\n{log or "(none listed)"}\n\n'
                       f'Diff of the control code:\n{diff or "(no changes)"}\n</changes>')
    else:
        changes = ('<changes>\nThe commit the sheet was last checked against isn\'t available, so there is '
                   'no diff. Compare the sheet with the code directly.\n</changes>')
    task = ('Update the sheet for the code above, and return it with a change summary. '
            'If nothing a driver would notice has changed, return the sheet unchanged.')
    return [{'type': 'text', 'text': block} for block in (code, sheet, changes, task)]


class Claude:
    def __init__(self):
        if not os.environ.get('ANTHROPIC_API_KEY'):
            raise Failure('ANTHROPIC_API_KEY is not set. In GitHub, add it under Settings > Secrets and '
                          'variables > Actions.')
        self.client = anthropic.Anthropic()
        self.system = (HERE / 'prompt.md').read_text(encoding='utf-8')
        self.schema = sheet_schema()
        self.cost = 0.0
        self.calls = 0

    def ask(self, messages):
        self.calls += 1
        with self.client.beta.messages.stream(
            model=MODEL,
            max_tokens=32000,
            system=self.system,
            messages=messages,
            thinking={'type': 'adaptive', 'display': 'summarized'},
            output_config={'effort': EFFORT, 'format': {'type': 'json_schema', 'schema': self.schema}},
            cache_control={'type': 'ephemeral'},
            # If a safety classifier declines the request, retry it on the recommended model.
            betas=['server-side-fallback-2026-07-01'],
            fallbacks='default',
        ) as stream:
            msg = stream.get_final_message()
            request_id = stream.request_id
        self.log(msg, request_id)
        if msg.stop_reason == 'refusal':
            details = getattr(msg, 'stop_details', None)
            category = getattr(details, 'category', None)
            raise Failure(f'Claude declined the request (category: {category}).')
        if msg.stop_reason == 'max_tokens':
            raise Failure('Claude ran out of output room before finishing the sheet.')
        text = ''.join(block.text for block in msg.content if block.type == 'text')
        return msg, text

    def log(self, msg, request_id):
        u = msg.usage
        cache_read = u.cache_read_input_tokens or 0
        cache_write = u.cache_creation_input_tokens or 0
        cost = (u.input_tokens * PRICE['input'] + u.output_tokens * PRICE['output']
                + cache_read * PRICE['cache_read'] + cache_write * PRICE['cache_write']) / 1e6
        self.cost += cost
        print(f'Call {self.calls} ({msg.model}): {u.input_tokens:,} input, {cache_write:,} cache write, '
              f'{cache_read:,} cache read, {u.output_tokens:,} output tokens, about ${cost:.2f}. '
              f'Request {request_id}.')
        thoughts = [b.thinking for b in msg.content if b.type == 'thinking' and getattr(b, 'thinking', '')]
        if thoughts:
            print('::group::Claude\'s reasoning (summary)' if GITHUB else '--- Claude\'s reasoning (summary)')
            print('\n\n'.join(thoughts))
            print('::endgroup::' if GITHUB else '---')


def image_block(path):
    data = base64.standard_b64encode(Path(path).read_bytes()).decode('ascii')
    return {'type': 'image', 'source': {'type': 'base64', 'media_type': 'image/png', 'data': data}}


def converse(claude, content, base, head, date, repo, tmp):
    """Returns (sheet, summary) once Claude's sheet passes the checks and its own review."""
    current = sheet_of(content)
    messages = [{'role': 'user', 'content': first_turn(repo, content, base, head)}]
    fonts = render.FONT_DIR.as_uri() + '/'
    summary = ''            # the latest change summary Claude wrote
    valid = None            # the last sheet that passed the checks, with its summary
    reviewed = None         # the last sheet Claude was shown drawn
    reviews = 0
    for _ in range(MAX_CALLS):
        msg, text = claude.ask(messages)
        messages.append({'role': 'assistant', 'content': msg.content})
        try:
            reply = json.loads(text)
            sheet = reply['sheet']
            summary = reply['change_summary'].strip() or summary
        except (ValueError, KeyError, TypeError) as e:
            messages.append({'role': 'user', 'content': f'That reply could not be read as the sheet JSON ({e}). '
                                                        'Return the whole sheet again in the required format.'})
            continue
        candidate = dict(content, **sheet, source_commit=head, updated=date)
        doc, problems = render.build(candidate, fonts)
        if problems:
            print(f'The renderer found {len(problems)} problem(s); sending them back:')
            for p in problems:
                print('  - ' + p)
            messages.append({'role': 'user', 'content':
                             "The renderer couldn't use that sheet, so nothing was drawn:\n"
                             + '\n'.join(f'- {p}' for p in problems)
                             + '\n\nFix these and return the whole sheet again. Keep everything else as it was.'})
            continue
        valid = (sheet, summary)
        if same(sheet, current):
            print('Claude found nothing on the sheet to change.')
            return sheet, ''
        if (reviewed is not None and same(sheet, reviewed)) or reviews >= MAX_REVIEWS:
            return valid
        reviews += 1
        reviewed = sheet
        pngs = render.render_pngs(doc, tmp, REVIEW_DPI, (f'review{reviews}-page1.png', f'review{reviews}-page2.png'))
        print(f'Sending the drawn pages back to Claude for review ({reviews} of {MAX_REVIEWS}).')
        messages.append({'role': 'user', 'content': [image_block(p) for p in pngs] + [{'type': 'text', 'text': (
            'This is the sheet as drawn: page 1, then page 2. Look at it the way a new drive team member '
            'would. Is every callout joined to the right button? Is anything unclear, misleading, cramped '
            'or missing? If it is good, return exactly the same sheet. If not, return the corrected sheet. '
            'Either way, keep change_summary describing every change from the original sheet.')}]})
    if valid:
        print('Out of attempts; using the last sheet that passed the checks.')
        return valid
    raise Failure(f'Claude did not produce a sheet that fits after {MAX_CALLS} attempts.')


def write_summary(path, text):
    if path:
        Path(path).write_text(text.rstrip() + '\n', encoding='utf-8')


def step_summary(text):
    path = os.environ.get('GITHUB_STEP_SUMMARY')
    if path:
        with open(path, 'a', encoding='utf-8') as fh:
            fh.write(text.rstrip() + '\n')


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--force', action='store_true', help='ask Claude even if the control code has not changed')
    ap.add_argument('--dry-run', action='store_true', help='print the request instead of sending it')
    ap.add_argument('--base', help='compare the code with this commit instead of checked_commit')
    ap.add_argument('--content', type=Path, default=render.CONTENT_FILE, help='sheet file to update')
    ap.add_argument('--summary-file', help='write the commit message here')
    args = ap.parse_args()

    repo = ROOT
    content = render.load_content(args.content)
    head = git('rev-parse', 'HEAD').strip()
    date = git('show', '-s', '--format=%cs', 'HEAD').strip()
    base = args.base or content.get('checked_commit')
    if base and not commit_exists(base):
        print(f'Commit {base[:7]} (last checked) is not in this clone; Claude will check the whole sheet.')
        base = None
    if base:
        base = git('rev-parse', base).strip()
        if not git('diff', '--stat', base, head, '--', *WATCHED).strip() and not args.force:
            print(f'The control code has not changed since {base[:7]}; nothing to do.')
            return 0

    if args.dry_run:
        system = (HERE / 'prompt.md').read_text(encoding='utf-8')
        blocks = first_turn(repo, content, base, head)
        text = '\n\n'.join(b['text'] for b in blocks)
        print(f'--- system prompt: {len(system):,} characters\n--- first message: {len(text):,} characters\n')
        print(text)
        return 0

    claude = Claude()
    with tempfile.TemporaryDirectory() as tmp:
        sheet, summary = converse(claude, content, base, head, date, repo, tmp)
    changed = not same(sheet, sheet_of(content))
    new = dict(content)
    if changed:
        new.update(sheet, source_commit=head, updated=date)
    new['checked_commit'] = head
    args.content.write_text(json.dumps(new, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')

    cost = f'{claude.calls} call(s) to {MODEL}, about ${claude.cost:.2f}'
    if changed:
        message = summary or 'Update controls cheat sheet'
        print(f'Updated the sheet ({cost}):\n{message}')
        write_summary(args.summary_file, f'{message}\n\nWritten by the controls cheat sheet workflow ({cost}).')
        step_summary(f'### Cheat sheet updated\n\n{message}\n\n{cost}')
    else:
        print(f'The sheet still matches the code ({cost}).')
        write_summary(args.summary_file, f'Controls cheat sheet still matches {head[:7]}\n\n'
                                         f'Checked by the controls cheat sheet workflow ({cost}).')
        step_summary(f'### Cheat sheet unchanged\n\nThe code changes since {(base or "")[:7]} '
                     f'don\'t affect the sheet.\n\n{cost}')
    return 0


if __name__ == '__main__':
    try:
        sys.exit(main())
    except anthropic.AuthenticationError:
        problem = 'The Anthropic API rejected ANTHROPIC_API_KEY. Check the repository secret.'
    except anthropic.PermissionDeniedError as e:
        problem = f'The API key is not allowed to use {MODEL}: {e.message}'
    except anthropic.RateLimitError:
        problem = 'The Anthropic API is rate limiting this key; try again later.'
    except anthropic.APIStatusError as e:
        problem = f'The Anthropic API returned an error ({e.status_code}): {e.message}'
    except anthropic.APIConnectionError:
        problem = 'Could not reach the Anthropic API.'
    except Failure as e:
        problem = str(e)
    print(f'::error::{problem}' if GITHUB else f'Error: {problem}', file=sys.stderr)
    sys.exit(1)
