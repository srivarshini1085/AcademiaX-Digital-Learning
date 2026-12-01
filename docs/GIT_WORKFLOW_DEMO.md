# Git workflow demo

Run these commands from the repository root in PowerShell. They are read-only and show the actual local history without changing commit authors or rewriting commits.

```powershell
# Confirm the current branch and whether the worktree is clean.
git status --short --branch

# Show the branch topology and all merge commits.
git log --graph --oneline --decorate --all

# Show the first-parent release history on main.
git log --graph --oneline --decorate --first-parent main

# Inspect the phase promotion commits.
git log --merges --oneline --decorate --all

# Compare the release branch with the integration branch.
git log --oneline main..develop

# Inspect the files included in a selected merge commit.
git show --stat --oneline <merge-commit>

# Show a selected Conventional Commit and its patch.
git show --format=fuller <commit>
```

Explain the convention: focused `feature/*` or `docs/*` branches start from `develop`, use Conventional Commit subjects, receive review and CI, and merge into `develop` with `--no-ff`. A reviewed `develop` is then promoted to `main` with `--no-ff`. Do not claim authorship on another person's behalf or change author metadata for the demo.
