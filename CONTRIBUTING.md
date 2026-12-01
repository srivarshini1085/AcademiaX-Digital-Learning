# Contributing

## Branching

Use the shared history `main <- develop <- feature/*` (and `docs/*` for documentation-only work).

1. Start new work from an up-to-date `develop`.
2. Create a focused branch, for example `feature/course-search` or `docs/team-architecture`.
3. Make small, scoped [Conventional Commits](https://www.conventionalcommits.org/), such as `feat(course): add module ordering` or `docs(team): add review guide`.
4. Open a pull request from the work branch into `develop`. Do not push routine work directly to `main`.
5. After review and passing CI, merge the work branch into `develop` with a merge commit. Promote a reviewed `develop` to `main` for a release.

## Pull request rules

- Keep each pull request focused and explain the behavior change and affected services.
- Link related issues, identify API/schema changes, and include migration or rollback notes when applicable.
- Add or update tests for behavior changes. For cross-service changes, run the relevant backend tests and frontend build.
- Confirm generated files, `.env`, credentials, database data, and build outputs are not included.
- Require at least one teammate review and passing CI before merging. Request review from the owner listed in [TEAM.md](TEAM.md) and `.github/CODEOWNERS`.
- Resolve all requested changes and conversations before merging. Prefer `--no-ff` merges for team branches so the workstream remains visible in Git history.

## Keeping a branch current and resolving conflicts

Use a merge from `develop` to preserve the shared branch history:

```powershell
git fetch origin
git switch feature/my-work
git merge origin/develop
```

For each conflict, inspect both sides and keep the intended behavior from both where appropriate. Do not resolve a conflict by blindly choosing one side.

```powershell
git status
# Edit each conflicted file, then review the result.
git diff --check
git diff
git add path\to\resolved-file
git commit
```

Run the relevant tests and build, push the updated branch, and ask the reviewer to re-check the resolution. If a database migration conflicts, coordinate one ordered migration sequence rather than renumbering or deleting a migration already applied elsewhere.

## Before requesting review

- [ ] Changes are scoped and commits use Conventional Commit subjects.
- [ ] Backend verification and/or frontend build pass for the changed area.
- [ ] API documentation, tests, and user-facing documentation are updated as needed.
- [ ] No secrets or local-only files are staged (`git diff --cached --check`).
- [ ] The pull request description states known limitations and test results.
