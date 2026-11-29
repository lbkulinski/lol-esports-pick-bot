# CLAUDE.md

## Project Overview

AWS Lambda function (Spring Boot, Spring Cloud Function, Java 25) that posts to a Discord webhook when a pro player picks a tracked League of Legends champion. Game data comes from Leaguepedia, state lives in DynamoDB, secrets in Secrets Manager, and errors go to Rollbar. See `README.md` for configuration and deployment.

The repository is public. Never commit secrets or webhook URLs.

## Commands

- `./mvnw clean verify` builds, tests, writes the coverage report to `target/site/jacoco` and produces the shaded jar at `target/<finalName>.jar`

## Architecture

- **Function** (`FunctionConfig`): the `gamePoster` supplier is the Lambda entry point. It reports exceptions to Rollbar and rethrows them
- **Services**: business logic and orchestration. `GamePostingService` coordinates the others
- **Repositories**: DynamoDB access through `DynamoDbEnhancedClient`
- **Clients**: one per external system (Leaguepedia, Discord, Secrets Manager), using `RestClient` for HTTP

Package layout: feature (`lol`, `discord`, `post`, `aws`) then layer (`client`, `service`, `repository`, `dto`, `model`, `exception`, `config`). Cross-cutting config lives in `common`.

## Annotation Ordering

Apply annotations in this order: **Spring → other libraries (Lombok, AWS SDK, Jackson) → JSpecify**

```java
@Service
@NullMarked
public final class MyService { }
```

## Null Safety

- New classes, records, interfaces and enums in `src/main` have `@NullMarked` (from `org.jspecify.annotations`)
- Test classes, exception classes, `@Configuration` classes, `Application` and the Jackson deserializers do not
- Use `@Nullable` on parameters or return types that can be null

## Code Style

- `final` on classes that are not designed for extension, except `@Configuration` classes and `Application`
- Constructor injection with `@Autowired`; dependencies are `private final` fields
- Qualify instance fields and methods with `this.`
- Use `var` when the right-hand side makes the type obvious; otherwise declare the type
- In multi-line method chains, align each `.` under the first one
- Separate logical steps with blank lines
- Build strings with `formatted`, using `private static final` templates for reused or long ones
- Guard parameters of public service, repository and client methods with `Objects.requireNonNull`; records do the same in a compact constructor
- No comments unless the why is non-obvious
- Read configuration with `@Value` on constructor or bean method parameters

## Dependencies

- Do not add dependencies without asking first

## Error Handling

- Each external system has its own unchecked exception (`LolFandomException`, `DiscordException`, `SecretsClientException`)
- `DiscordException` deliberately carries no cause, so the webhook URL cannot leak into logs or Rollbar
- Secret records override `toString` to redact their values; do the same for any new secret
- Do not catch and continue in the posting flow without discussing it: the first failure stops the run

## DynamoDB Conventions

Both tables have a string partition key `id` and no sort key.

- Champion configurations (`app.aws.dynamodb.tables.champion-configurations`): `id`, `displayName`, `enabled`. Read with a scan
- Posted games (`app.aws.dynamodb.tables.posted-games`): `id` is the Leaguepedia game ID. Read with `BatchGetItem` in batches of 100
- Model records use Lombok `@Builder` with `@DynamoDbImmutable`

A game is marked as posted only after the Discord post succeeds. The webhook is called with `wait=true` for this reason: without it, Discord reports no error when a message fails to save. A failure between the two can cause a duplicate post, but never a game recorded as posted that was not.

## Known Limitations

- `LolFandomClient` does not escape apostrophes or encode ampersands in champion names. The tests for both are `@Disabled`. Only Draven is tracked for now, so this has been left alone
- Games are recorded by game ID alone, so a game with two tracked champions is posted once
- Posts are not paced, so a large backlog can hit Discord's rate limit and end the run. Later runs post the rest
- One Leaguepedia row missing a required `Game` field fails the whole response, and so the run

## Testing

- JUnit with `@ExtendWith(MockitoExtension.class)` and strict stubs; no Spring context
- AssertJ for assertions (`assertThat`, `assertThatThrownBy`)
- Test names follow `methodName_condition_expectedResult`, grouped in `@Nested` classes with `@DisplayName`
- Separate arrange, act and assert with blank lines; one behavior per test
- Use `@ParameterizedTest` when only the inputs vary
- Use `ArgumentCaptor` to check what was passed to a mock when an exact value cannot be matched directly
- No real network or AWS calls:
  - HTTP clients: `MockRestServiceServer` bound to a `RestClient.Builder`
  - Repositories: a real `DynamoDbEnhancedClient` over a mocked `DynamoDbClient`
  - `SecretsClient`: `mockConstruction(SecretCache.class)`
- Do not change production code while writing tests. Flag bugs and unclear behavior instead
- If production code has a bug that is not being fixed, write the test for the intended behavior and mark it `@Disabled` with the reason

## Changelog and Releases

- Record user-visible and operational changes under `[Unreleased]` in `CHANGELOG.md`, in [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) format
- Pushing a `v*` tag **deploys to production**. The tag must match the `pom.xml` version and point to a commit on `main`. Never create or push a tag unless asked
- A release publishes a Lambda version and moves the `live` alias to it. SnapStart snapshots the application after startup, so do not fetch or cache anything at startup that must be fresh on each invocation
- Pin every GitHub Action to a full commit SHA with the version in a comment, and keep AWS credentials out of jobs that run third-party actions where possible
- In workflows, build with `./mvnw`, set `timeout-minutes` on every job, set `persist-credentials: false` on every checkout and pass `${{ }}` values into scripts through `env:`
- In `release.yaml`, keep the `build`, `deploy` and `release` jobs separate: only `deploy` can request AWS credentials, and only `release` can write to the repository. `build` has neither and uses no dependency cache. Otherwise keep it aligned with the equivalent workflow in the owner's other Lambda
