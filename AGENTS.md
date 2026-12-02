# AGENTS.md - DeathChest

## Mandatory: GitHub-only build/test/launch

**Never compile, test, launch, run Gradle, run Minecraft, or do any CPU-intensive verification locally on this machine.** Local runs can overload the machine.

All verification must happen on GitHub Actions:

- Build: `.github/workflows/build.yml`
- Runtime/in-game tests: `.github/workflows/runtime-test.yml`
- Inspect: `gh run list --repo FrameFlags/DeathChest`, `gh run view <id> --repo FrameFlags/DeathChest --log-failed`

Allowed locally: edit files, git commit/push, `gh` inspection commands, small text operations. Forbidden locally: `./gradlew`, `java`, launcher tests, any build/test/launch.

If you need a test, implement it so it runs headless in GitHub Actions and verify via CI logs/artifacts.
