# AGENTS.md

Instructions for AI coding agents working in this repository. For the stack, commands and project layout see `README.md`. Planned changes are tracked with OpenSpec in `openspec/`.

## Coding conventions

Follow `docs/CODING_STYLES.md` for all code you write or change: **KISS** (simplest thing that meets the spec), **YAGNI** (nothing the task or spec does not require) and **SOLID** (where there are real collaborators). Read it before implementing a task, and run through its closing checklist before you finish. Follow `docs/ARCHITECTURE.md` for where code lives; in the web app that includes the smart / dumb component rule.

## Picking up an issue

Work is tracked as GitHub issues on the project board **CCards** (https://github.com/users/tclaes/projects/1, repository `tclaes/ccards`). The board has a `Status` field with the options `Todo`, `In Progress` and `Done`.

**As soon as you pick up an issue (before writing a proposal or any code), move its board item from `Todo` to `In Progress`.** "Picking up" means the user asks you to start, propose, apply or fix an issue (for example "start issue #5"). Do not move an item for issues you only read or discuss.

**After moving the item, create the OpenSpec change with the `openspec-propose` skill** (`/opsx:propose`), using the issue as input (title, Why / What Changes / Impact, draft scenarios, task checklist). Do this before writing any code; implementation follows with `openspec-apply-change`. Skip the proposal only if the issue already links an existing OpenSpec change, and say so in your reply.

Run these from any directory in the repo (needs the `gh` token scope `project`). Replace `<N>` with the issue number:

```sh
# 1. Find the board item id of the issue
ITEM_ID=$(gh project item-list 1 --owner tclaes --limit 200 --format json \
  | python3 -c "import json,sys; print(next(i['id'] for i in json.load(sys.stdin)['items'] if i['content'].get('number')==<N> and i['content'].get('repository')=='tclaes/ccards'))")

# 2. Set Status to In Progress
gh project item-edit --id "$ITEM_ID" \
  --project-id PVT_kwHOAMhBNM4BsZHn \
  --field-id PVTSSF_lAHOAMhBNM4BsZHnzhqnexg \
  --single-select-option-id 47fc9ee4
```

Reference ids (re-read them with `gh project field-list 1 --owner tclaes --format json` if a command fails with "not found"):

| What                 | Id                               |
| -------------------- | -------------------------------- |
| Project              | `PVT_kwHOAMhBNM4BsZHn`           |
| `Status` field       | `PVTSSF_lAHOAMhBNM4BsZHnzhqnexg` |
| Option `Todo`        | `f75ad846`                       |
| Option `In Progress` | `47fc9ee4`                       |
| Option `Done`        | `98236657`                       |

Rules:

- Only move items that are currently `Todo`. If the item is already `In Progress` or `Done`, leave it and tell the user.
- If the issue is not on the board, or the command fails (missing `project` scope, no network), do not stop the task: say so in your reply and carry on.
- In cloud sessions (Claude Code on the web, project threads) `gh project` is refused because it needs GraphQL. Skip the move there, carry on with the task, and tell the user in your reply that the item still needs to be moved to `In Progress` by hand or from a local session.
- Verify the move: `gh project item-list 1 --owner tclaes --format json` shows `"status": "In Progress"` for the item.
- Say in your reply that you moved the item.
- Do not move items to `Done` yourself; that happens when the pull request is merged and the issue is closed.

## After coding is complete

The two steps below use the `sentry-skills` plugin. If it is not installed in your session (for example in cloud sessions), skip both steps, carry on, and say in your reply that the simplifier and review were not run so the user can run them locally before merging. Do not substitute another skill silently.

**When the implementation is finished (all tasks done, tests passing) and before you commit or open the pull request, run `/sentry-skills:code-simplifier`** on the code you changed. It simplifies and cleans up recently modified code without changing behavior.

- Only run it on the files you changed in this task, not on the whole repository.
- After it makes changes, re-run the checks for the touched projects (`npx nx affected -t lint test build`) and make sure they still pass.
- Skip it for changes that touch no code (docs-only, OpenSpec artifacts only) and say so in your reply.

**After the simplifier has run (and the checks pass again), run `/sentry-skills:code-review`** on the same changes, still before you commit or open the pull request.

- Fix the findings that are correct and in scope, then re-run `npx nx affected -t lint test build`. Mention findings you deliberately did not fix, with the reason, in your reply.
- Order matters: simplifier first, review second, so the review sees the final code.
- Skip it under the same conditions as the simplifier (no code changed) and say so in your reply.

## Before merging

**Archive the OpenSpec change before the pull request is merged**, with the `openspec-archive-change` skill (`/opsx:archive`), and commit the result to the same pull request. Do not merge first and archive in a follow-up pull request.

- Archive once the review fixes are in and CI is green, so the archived change matches what is merged. The archive moves the change to `openspec/changes/archive/` and syncs its delta specs into `openspec/specs/`.
- Re-run `npx nx affected -t lint test build` if the archive touched anything besides `openspec/`.
- Skip it only for a pull request that has no OpenSpec change, and say so in your reply.
