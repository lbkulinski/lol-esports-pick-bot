# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Changed

- Releases build, deploy and create the GitHub release in separate jobs, so the build runs without AWS credentials or a dependency cache.
- GitHub Actions are pinned to commit SHAs, jobs have timeouts and checkouts do not keep the repository token.
- A new push to a pull request cancels its previous build.
- Builds use the Maven wrapper, which pins Maven 3.9.11 and verifies its checksum.
- The deployable jar, including the one attached to GitHub releases, no longer has the `-aws` suffix.

## [1.0.1] - 2026-11-28

### Added

- Releases wait for the published version to be active, then point the `live` alias at it, so the function can be invoked with SnapStart. The deploy role needs permission to read, create and update the alias and to read the version's status.

### Changed

- Upgraded Spring Cloud from 2025.1.1 to 2026.0.0.
- Upgraded the AWS SDK from 2.41.34 to 2.59.9.
- Upgraded Rollbar from 2.1.0 to 2.4.0.
- Upgraded the AWS Secrets Manager caching client from 2.2.0 to 2.2.1.
- Upgraded the JaCoCo Maven plugin from 0.8.14 to 0.8.16.

## [1.0.0] - 2026-11-28

First versioned release. Changes are relative to the previous unversioned build.

### Added

- README, changelog and `CLAUDE.md`.
- Unit tests for the services, repositories, clients and deserializers, with a JaCoCo coverage report.
- A null or blank application secret is rejected with a `SecretsClientException`.

### Changed

- Posts are sent to a Discord webhook instead of X (Twitter).
- Post text is now `<player> played me at <tournament>! <VOD>`.
- New games are posted oldest first.
- A game is recorded as posted only after Discord confirms the message was saved.
- Champion names containing an ampersand are no longer supported.
- Previously posted games are looked up in batches, which requires the `dynamodb:BatchGetItem` permission.
- The application secret now holds `rollbar.accessToken` and `discord.webhookUrl`.
- The Rollbar code version comes from the build, replacing the `APP_ROLLBAR_CODE_VERSION` environment variable.
- Upgraded to Spring Boot 4.2.
- Tests now run on pull requests, on pushes to `main` and before each deployment.
- Deployments are triggered by `v*` tags instead of pushes to `main`, and create a GitHub release. The tagged commit must be on `main`.
- Deployment settings are read from GitHub repository variables.

### Removed

- X (Twitter) posting and its credentials.
- Fandom (MediaWiki) login and its credentials.
- The log message for each posted game.

[unreleased]: https://github.com/lbkulinski/lol-esports-pick-bot/compare/v1.0.1...HEAD
[1.0.1]: https://github.com/lbkulinski/lol-esports-pick-bot/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/lbkulinski/lol-esports-pick-bot/releases/tag/v1.0.0
