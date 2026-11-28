# LoL Esports Pick Bot

An AWS Lambda function that posts to Discord when a pro player picks a tracked League of Legends champion.

## How it works

Each invocation:

1. Reads the enabled champions from DynamoDB.
2. Fetches up to 50 recent games with a VOD for each champion from [Leaguepedia](https://lol.fandom.com).
3. Skips games that have already been posted.
4. Posts the rest to a Discord webhook, oldest first, and records each one after Discord confirms the message.

Messages are written from the champion's point of view:

```
<player> played me at <tournament>! <VOD>
```

The run stops at the first failure, which is reported to Rollbar. Games that were not recorded are retried on the next run.

## Requirements

- Java 25
- An AWS account, a Discord webhook and a Rollbar project

## Build and test

```sh
./mvnw clean verify
```

The Maven wrapper downloads Maven on first use. This produces the deployable jar at `target/lol-esports-pick-bot-<version>.jar` and the coverage report at `target/site/jacoco/index.html`. The tests do not call AWS, Discord or Leaguepedia.

## Configuration

### Environment variables

| Variable | Description |
|---|---|
| `APP_ROLLBAR_ENVIRONMENT` | Environment name reported to Rollbar |
| `APP_AWS_SECRETS_MANAGER_ID` | ID of the application secret |
| `APP_AWS_DYNAMODB_TABLES_CHAMPION_CONFIGURATIONS` | Champion configuration table name |
| `APP_AWS_DYNAMODB_TABLES_POSTED_GAMES` | Posted games table name |
| `AWS_REGION` | AWS region (set automatically by Lambda) |

### Secret

The Secrets Manager secret is a JSON string:

```json
{
  "rollbar": { "accessToken": "<token>" },
  "discord": { "webhookUrl": "<webhook URL>" }
}
```

The Rollbar access token is read at startup, so SnapStart freezes it into each published version. After rotating it, make a new release.

### DynamoDB tables

Both tables use a string partition key named `id`.

| Table | Attributes |
|---|---|
| Champion configurations | `id` (string), `displayName` (string), `enabled` (boolean) |
| Posted games | `id` (string, the Leaguepedia game ID) |

`displayName` must match the champion's name on Leaguepedia. Names containing an apostrophe or ampersand (such as Kai'Sa or Nunu & Willump) are not supported yet.

Posted games are recorded by game ID only, so a game that includes two tracked champions is posted once.

## Deployment

### Lambda

- **Runtime:** Java 25
- **SnapStart:** set to `PublishedVersions`
- **Handler:** `org.springframework.cloud.function.adapter.aws.FunctionInvoker::handleRequest`
- **Permissions:** `secretsmanager:DescribeSecret` and `secretsmanager:GetSecretValue` on the secret, `dynamodb:Scan` on the champion configuration table, and `dynamodb:BatchGetItem` and `dynamodb:PutItem` on the posted games table

The function takes no input. Each release publishes a version and points the `live` alias at it. Invoke the alias, not the unqualified function, on whatever schedule you want new games to be posted. SnapStart applies only to published versions.

### GitHub Actions

Pull requests to `main` and pushes to `main` are built and tested. Pushing a `v*` tag builds and tests, deploys the function and moves the `live` alias, then creates a GitHub release with the jar and that version's changelog section. These run as separate jobs, so the build has no AWS credentials.

To release:

1. Set the version in `pom.xml`.
2. Add a section for it to `CHANGELOG.md`, with its link at the bottom.
3. Merge into `main`.
4. Tag the merged commit and push the tag. The tag must match the `pom.xml` version and point to a commit on `main`, or the release fails before deploying.

```sh
git switch main && git pull
git tag v<version>
git push origin v<version>
```

The deploy role's trust policy must allow tag refs. The role also needs these permissions:

- `s3:PutObject` and `s3:GetObject` on the bucket's objects
- `lambda:UpdateFunctionCode`, `lambda:PublishVersion`, `lambda:GetAlias`, `lambda:CreateAlias` and `lambda:UpdateAlias` on the function
- `lambda:GetFunctionConfiguration` on the function and its versions

Deployment needs these repository variables:

| Variable | Description |
|---|---|
| `AWS_ROLE_ARN` | Role assumed through GitHub OIDC |
| `AWS_REGION` | Region of the function |
| `LAMBDA_FUNCTION_NAME` | Function to update |
| `S3_BUCKET_NAME` | Bucket the jar is uploaded to |
