# twitch/repository — Persistence Layer

**Generated:** 2026-09-08

## OVERVIEW
Micronaut Data JDBC persistence for Twitch accounts, EventSub webhook subscriptions, and custom rewards. Accounts and webhook subscriptions use `XxxData` + `XxxDataRepository` + `XxxRepository`; reward rows are read/written through `TwitchRewardDataRepository` directly and wrapped by the account/reward domain objects.

## WHERE TO LOOK
| Task | Location |
|------|----------|
| Account persistence | `TwitchAccountData` + `TwitchAccountDataRepository` |
| Linked account domain object | `TwitchAccount` (returned as `CompletableFuture<Optional<TwitchAccount>>` by `TwitchAccountRepository.findByTwitchId`) |
| Chat messages | `TwitchChat`, obtained from `TwitchAccount.chat()` |
| Webhook subscriptions | `TwitchWebhook` + `TwitchWebhookRepository` |
| Custom rewards | `TwitchRewardData` + `TwitchRewardDataRepository` + `TwitchReward` |
| Reward access rule | `RewardAccessRuleData` (row JSON) + `RewardAccessRule` (`evaluate`) |

## CONVENTIONS
- `XxxData` = `@MappedEntity` record with `@MappedProperty` snake_case columns; `XxxDataRepository` = `@JdbcRepository(dialect = POSTGRES)` extending `CrudRepository`; `XxxRepository` = `@Singleton` facade holding business logic.
- Schema `twitch`, managed by Flyway migrations `V1..V8` in `src/main/resources/db/migration/`.
- Account/webhook facades are the classes injected elsewhere; reward rows are the exception and are accessed through `TwitchRewardDataRepository` directly.
- Lookups by natural key (twitchId, recipientId, refreshTokenId) return `Optional`; the redemption-path lookups (`TwitchAccountRepository.findByTwitchId`, `TwitchAccount.reward`) are `CompletableFuture` queries executed by Micronaut Data so the caller is never blocked.

## ANTI-PATTERNS
- Do NOT bypass `TwitchAccountRepository`/`TwitchWebhookRepository` (reward rows use `TwitchRewardDataRepository` directly by design).
- Do NOT add columns without a matching Flyway migration.

## NOTES
- `TwitchAccount` is the account aggregate: it exposes the account-bound `TwitchChat` via `chat()` and resolves its linked reward asynchronously via `reward(type)` (`CompletableFuture<Optional<TwitchReward>>`). It constructs `TwitchReward` with itself as the parent account, the `TwitchClient` and a `RewardAccessRule` built from the row's `allowRule`, so the reward never looks the account up again.
- `TwitchChat` is the domain wrapper around `TwitchClient` chat calls: messages are sent as the linked account in its own channel, so callers only pass the content to `send`.
- `TwitchReward` is a domain object, not a row wrapper: `execute` evaluates the linked `RewardAccessRule` for the redeemer and then either calls `addMedia` or logs the denial and denies the redemption (`denyRedemption`). `addMedia` returns a future for the asynchronous `media.add` RPC. On failure it cancels the redemption first through `TwitchClient.cancelRedemption` (`CANCELED`, returns channel points) and only then dispatches the failure reason through `account().chat()` without joining the chat future. Its `account()` returns the linked `TwitchAccount`; `accessRule()` returns the `RewardAccessRule`.
- `TwitchRewardDataRepository` is used directly by `TwitchAccount` (lookup by recipient + type) and `ConfigListener` (create, and rule update on the recipient + type row); reward objects are created by `TwitchAccount`.
- Known TODO: `TwitchAccountRepository.create` saves without checking for duplicate accounts.
- `TwitchAccountData` maps to table `accounts`; `twitch_id` is the `@Id`.