package io.github.opendonationassistant.twitch.repository;

import io.github.opendonationassistant.commons.logging.ODALogger;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.github.opendonationassistant.twitch.repository.RewardAccessRuleData.Mode;
import io.github.opendonationassistant.twitch.repository.RewardAccessRuleData.Role;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

public class RewardAccessRule {

  private static final String SELECTED_REASON =
    "этот заказ доступен не всем зрителям";

  private final ODALogger log = new ODALogger(this);
  private final @Nullable RewardAccessRuleData data;
  private final TwitchAccount account;
  private final TwitchClient twitch;

  public RewardAccessRule(
    @Nullable RewardAccessRuleData data,
    TwitchAccount account,
    TwitchClient twitch
  ) {
    this.data = data;
    this.account = account;
    this.twitch = twitch;
  }

  public record Redeemer(
    @Nullable String broadcasterId,
    @Nullable String userId,
    @Nullable String login,
    @Nullable String displayName
  ) {}

  public CompletableFuture<RewardAccessDecision> evaluate(Redeemer redeemer) {
    if (data == null) {
      return CompletableFuture.completedFuture(
        RewardAccessDecision.allow(Mode.ALL)
      );
    }
    final var mode = data.resolvedMode();
    return switch (mode) {
      case ALL -> CompletableFuture.completedFuture(
        RewardAccessDecision.allow(mode)
      );
      case SELECTED -> evaluateSelected(data, redeemer);
    };
  }

  private CompletableFuture<RewardAccessDecision> evaluateSelected(
    RewardAccessRuleData data,
    Redeemer redeemer
  ) {
    if (isExcluded(data, redeemer)) {
      return CompletableFuture.completedFuture(
        denied(RewardAccessDecision.EXCLUDED)
      );
    }
    if (isAllowListed(data, redeemer)) {
      return CompletableFuture.completedFuture(
        RewardAccessDecision.allow(Mode.SELECTED)
      );
    }
    return evaluateRoles(data.requestedRoles(), redeemer);
  }

  private static boolean isExcluded(
    RewardAccessRuleData data,
    Redeemer redeemer
  ) {
    return (
      data.excludesUser(redeemer.login()) ||
      data.excludesUser(redeemer.displayName())
    );
  }

  private static boolean isAllowListed(
    RewardAccessRuleData data,
    Redeemer redeemer
  ) {
    return (
      data.allowsUser(redeemer.login()) ||
      data.allowsUser(redeemer.displayName())
    );
  }

  private CompletableFuture<RewardAccessDecision> evaluateRoles(
    List<Role> roles,
    Redeemer redeemer
  ) {
    final var denied = denied(RewardAccessDecision.ALLOW_RULE);
    CompletableFuture<Boolean> held = CompletableFuture.completedFuture(false);
    for (var role : roles) {
      held = held.thenCompose(found ->
        found ? CompletableFuture.completedFuture(true) : holds(role, redeemer)
      );
    }
    return held.thenApply(found ->
      found ? RewardAccessDecision.allow(Mode.SELECTED) : denied
    );
  }

  private static RewardAccessDecision denied(String deniedBy) {
    return RewardAccessDecision.deny(Mode.SELECTED, SELECTED_REASON, deniedBy);
  }

  private CompletableFuture<Boolean> holds(Role role, Redeemer redeemer) {
    return switch (role) {
      case BROADCASTER -> CompletableFuture.completedFuture(
        isBroadcaster(redeemer)
      );
      case MODERATOR -> lookup(redeemer, role, (broadcasterId, userId) ->
        twitch
          .getModerator(
            account.recipientId(),
            account.refreshTokenId(),
            broadcasterId,
            userId
          )
          .thenApply(response -> hasEntries(response.data()))
      );
      case VIP -> lookup(redeemer, role, (broadcasterId, userId) ->
        twitch
          .getVip(
            account.recipientId(),
            account.refreshTokenId(),
            broadcasterId,
            userId
          )
          .thenApply(response -> hasEntries(response.data()))
      );
      case SUBSCRIBER -> lookup(redeemer, role, (broadcasterId, userId) ->
        twitch
          .getSubscriber(
            account.recipientId(),
            account.refreshTokenId(),
            broadcasterId,
            userId
          )
          .thenApply(response -> hasEntries(response.data()))
      );
    };
  }

  private CompletableFuture<Boolean> lookup(
    Redeemer redeemer,
    Role role,
    BiFunction<String, String, CompletableFuture<Boolean>> query
  ) {
    final var userId = redeemer.userId();
    if (userId == null || userId.isBlank()) {
      return CompletableFuture.completedFuture(false);
    }
    try {
      return query
        .apply(broadcasterId(redeemer), userId)
        .exceptionally(failure -> {
          logNotHeld(role, failure);
          return false;
        });
    } catch (RuntimeException e) {
      logNotHeld(role, e);
      return CompletableFuture.completedFuture(false);
    }
  }

  private boolean isBroadcaster(Redeemer redeemer) {
    final var userId = redeemer.userId();
    return userId != null && userId.equals(broadcasterId(redeemer));
  }

  private String broadcasterId(Redeemer redeemer) {
    final var fromEvent = redeemer.broadcasterId();
    return fromEvent == null || fromEvent.isBlank()
      ? account.twitchId()
      : fromEvent;
  }

  private static boolean hasEntries(@Nullable List<?> entries) {
    return entries != null && !entries.isEmpty();
  }

  private void logNotHeld(Role role, Throwable failure) {
    log.warn(
      "Failed to resolve twitch role, treating the role as not held",
      Map.of(
        "role",
        role.id(),
        "recipientId",
        account.recipientId(),
        "status",
        status(failure),
        "error",
        Objects.toString(failure.getMessage(), "")
      )
    );
  }

  private static String status(Throwable failure) {
    @Nullable
    Throwable current = failure;
    while (current != null) {
      if (current instanceof HttpClientResponseException response) {
        return String.valueOf(response.getStatus().getCode());
      }
      current = current.getCause();
    }
    return "";
  }
}
