# Release guide

`adf4j` releases are automated with GitHub Actions and JReleaser.

One full release publishes:

| Artifact                                                    | Destination           |
| ----------------------------------------------------------- | --------------------- |
| `dev.nthings:adf4j-core` jar, sources, javadocs, SBOM       | Maven Central         |
| `dev.nthings:adf4j-markdown` jar, sources, javadocs, SBOM   | Maven Central         |
| `dev.nthings:adf4j-validation` jar, sources, javadocs, SBOM | Maven Central         |
| `adf4j-cli-<version>-linux-x86_64.tar.gz`                   | GitHub release asset  |
| `adf4j-cli-<version>-osx-aarch64.tar.gz`                    | GitHub release asset  |
| `adf4j-cli-<version>-windows-x86_64.zip`                    | GitHub release asset  |
| `adf4j-wasm-<version>.zip`                                  | GitHub release asset  |
| `@nthings.dev/adf4j-wasm`                                   | npm registry          |
| Checksums and `.asc` signatures                             | GitHub release assets |

Only the three Java library artifacts are published to Maven Central. The native CLI is distributed from GitHub Releases. The WASM bundle is distributed from GitHub Releases and npm.

## Release model

`pom.xml` is the version source of truth.

- Development versions end in `-SNAPSHOT`, for example `1.1.0-SNAPSHOT`.
- Release versions do not end in `-SNAPSHOT`, for example `1.1.0` or `1.1.0-rc.1`.
- Tags are `v<version>`.
- Versions with a hyphen, such as `1.1.0-rc.1`, become GitHub pre-releases.

JReleaser creates the tag and GitHub release. The workflow commits the release-version bump before publishing and the next `-SNAPSHOT` bump after publishing.

Treat these as release-significant surfaces:

- exported Java API of `adf4j-core`, `adf4j-markdown`, and `adf4j-validation`;
- ADF-to-Markdown conversion behavior, diagnostics, metadata, and unresolved references;
- CLI commands, options, exit codes, stdout/stderr contracts, and output formats;
- WASM bridge API, loader behavior, and packaged examples;
- Java/GraalVM/Binaryen runtime or build requirements.

## Required setup

Repository secrets:

| Secret                            | Purpose                                            |
| --------------------------------- | -------------------------------------------------- |
| `JRELEASER_GPG_PUBLIC_KEY`        | Armored public signing key                         |
| `JRELEASER_GPG_SECRET_KEY`        | Armored private signing key                        |
| `JRELEASER_GPG_PASSPHRASE`        | Signing key passphrase                             |
| `JRELEASER_MAVENCENTRAL_USERNAME` | Maven Central Portal token username                |
| `JRELEASER_MAVENCENTRAL_PASSWORD` | Maven Central Portal token password                |
| `NPM_TOKEN`                       | npm automation token for `@nthings.dev/adf4j-wasm` |

The Release workflow pushes version commits with `GITHUB_TOKEN`, so branch protection must allow that path or the version commits need to be done manually.

Relevant files:

- [`justfile`](justfile) - build, test, and release recipes shared by local runs and CI.
- [`pom.xml`](pom.xml) - version, reactor, and Central `publication` staging.
- [`adf4j-core/pom.xml`](adf4j-core/pom.xml), [`adf4j-markdown/pom.xml`](adf4j-markdown/pom.xml), and [`adf4j-validation/pom.xml`](adf4j-validation/pom.xml) - published library artifacts.
- [`adf4j-cli/pom.xml`](adf4j-cli/pom.xml) - native CLI build.
- [`adf4j-wasm/pom.xml`](adf4j-wasm/pom.xml) - WASM build.
- [`adf4j-wasm/src/npm`](adf4j-wasm/src/npm) - npm package metadata and loader.
- [`jreleaser.yml`](jreleaser.yml) - signing, deploy, release, checksums, assets.
- [`.github/workflows/release.yml`](.github/workflows/release.yml) and [`.github/workflows/snapshot.yml`](.github/workflows/snapshot.yml) - release automation.

## Before release

Confirm:

- `main` is green.
- User-facing commits follow Conventional Commits for release notes.
- The current POM version is the expected `X.Y.Z-SNAPSHOT`.
- The docs match the released behavior. The build checks their Java and JSON examples, but not the CLI and JavaScript ones.
- Conversion, CLI, WASM, parser, URL, macro, and HTML-rendering changes have focused tests.

Useful local checks (recipes from the [`justfile`](justfile), the same ones CI runs):

```bash
just verify
just stage
find target/staging-deploy -type f | sort
```

Optional CLI/WASM checks:

```bash
just native
just wasm
just wasm-smoke
```

## Cut release

Run **Actions** -> **Release** -> **Run workflow** on `main`, or dispatch it from a checkout with
`just release <releaseVersion> [nextVersion] [dryRun]` (for example `just release 1.0.2 1.1.0-SNAPSHOT`).

Inputs:

- `releaseVersion`: version to publish, for example `1.1.0` or `1.1.0-rc.1`.
- `nextVersion`: next development version, for example `1.2.0-SNAPSHOT`.
- `dryRun`: build and validate without committing, tagging, publishing, or creating a release.

If `nextVersion` is blank, the workflow bumps the minor version after a release, and stays on the same version after a pre-release:

```text
1.1.0      -> 1.2.0-SNAPSHOT
1.1.0-rc.1 -> 1.1.0-SNAPSHOT
```

The workflow runs:

`Prepare` -> native CLI builds -> WASM build + npm pack -> npm publish -> `jreleaser full-release` -> `Finalize`.

## Dry run

Use dry runs before changing release infrastructure or credentials.

A dry run builds native/WASM assets, stages the library, and runs:

```bash
jreleaser full-release --dry-run
```

It also packages `@nthings.dev/adf4j-wasm` for npm and runs `npm publish --dry-run`. It skips commits, tags, Central deployment, npm publication, attestations, GitHub release creation, and the final version bump. Inspect the uploaded `jreleaser-logs` artifact.

## Verify release

Check:

- `main` has the release commit and the next snapshot commit.
- `https://github.com/thiagogcm/adf4j/releases/tag/v<version>` exists.
- release notes, native CLI archives, WASM zip, checksums, and signatures are present.
- `adf4j-core`, `adf4j-markdown`, and `adf4j-validation` appear in Maven Central Portal at `<version>`.
- `@nthings.dev/adf4j-wasm@<version>` appears in npm with the expected dist-tag (`latest` for stable releases, `next` for pre-releases).
- GitHub artifact attestations exist for jars, release archives, and the npm tarball.

Maven Central releases are immutable. Fix bad releases with a new patch version.

## Snapshots

The **Publish snapshot** workflow publishes snapshots of the three library artifacts only. It does not publish npm snapshots. It runs on relevant pushes to `main` and manually, self-skips unless the version ends in `-SNAPSHOT`, stages with `-Ppublication`, and runs:

```bash
jreleaser deploy
```

Consumers can use:

```xml
<repositories>
  <repository>
    <id>central-snapshots</id>
    <url>https://central.sonatype.com/repository/maven-snapshots/</url>
    <releases><enabled>false</enabled></releases>
    <snapshots><enabled>true</enabled></snapshots>
  </repository>
</repositories>
```

Snapshots are mutable; republish by pushing again or rerunning the workflow.

## Recovery

Start with the uploaded JReleaser logs: `trace.log` and `output.properties`.

- Central rejection: inspect `target/staging-deploy` and Central validation messages.
- Existing tag or release: `overwrite: false` means reruns will not replace `v<version>`.
- Final bump failure: manually set `nextVersion`, commit, and push `main`.
- Native or WASM failure: fix the platform build, clean partial release state, and rerun after a dry run.

Cleanup before rerunning a failed unpublished release:

```bash
gh release delete vX.Y.Z --yes 2>/dev/null || true
git push --delete origin vX.Y.Z 2>/dev/null || true
git revert --no-edit <release-commit-sha>
git push origin main
```
