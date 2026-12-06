# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [1.0.2] - 2026-12-06

### Changed

- The release workflow now has separate build, deploy, and release jobs.
- Harden the GitHub Actions workflows and verify the Maven download with a SHA-256 checksum.
- The shaded jar no longer has the `-aws` suffix.
- Upgraded the AWS SDK from 2.59.9 to 2.59.15.
- Upgraded the Maven wrapper's Maven from 3.9.11 to 3.10.2.
- Updated `aws-actions/configure-aws-credentials` to 6.3.2 and `softprops/action-gh-release` to 3.0.5.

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

[unreleased]: https://github.com/lbkulinski/lol-esports-pick-bot/compare/v1.0.2...HEAD
[1.0.2]: https://github.com/lbkulinski/lol-esports-pick-bot/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/lbkulinski/lol-esports-pick-bot/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/lbkulinski/lol-esports-pick-bot/releases/tag/v1.0.0
