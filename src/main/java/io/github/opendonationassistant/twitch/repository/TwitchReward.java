package io.github.opendonationassistant.twitch.repository;

import io.github.opendonationassistant.commons.logging.ODALogger;
import io.github.opendonationassistant.events.media.MediaRPC.AddMediaRequest;
import io.github.opendonationassistant.events.media.MediaRPC.AddMediaResponse;
import io.github.opendonationassistant.integration.media.MediaRPC;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import org.jspecify.annotations.Nullable;

public class TwitchReward {

  private static final int MAX_CHAT_MESSAGE_LENGTH = 500;
  private static final String UNKNOWN_FAILURE = "неизвестная ошибка";

  private final ODALogger log = new ODALogger(this);
  private final TwitchRewardData data;
  private final MediaRPC mediaRPC;
  private final TwitchAccount account;
  private final TwitchClient twitch;
  private final RewardAccessRule accessRule;

  public TwitchReward(
    TwitchRewardData data,
    MediaRPC mediaRPC,
    TwitchAccount account,
    TwitchClient twitch,
    RewardAccessRule accessRule
  ) {
    this.data = data;
    this.mediaRPC = mediaRPC;
    this.account = account;
    this.twitch = twitch;
    this.accessRule = accessRule;
  }

  public TwitchRewardData data() {
    return data;
  }

  public TwitchAccount account() {
    return account;
  }

  public RewardAccessRule accessRule() {
    return accessRule;
  }

  public CompletableFuture<Void> execute(
    RewardAccessRule.Redeemer redeemer,
    @Nullable String redemptionId,
    String mediaId,
    String url,
    String requester
  ) {
    return accessRule
      .evaluate(redeemer)
      .thenCompose(decision -> {
        if (decision.allowed()) {
          return addMedia(redemptionId, mediaId, url, requester);
        }
        logDenial(decision, requester);
        return denyRedemption(redemptionId, requester, decision.reason());
      });
  }

  private void logDenial(RewardAccessDecision decision, String requester) {
    log.info(
      "Denied reward redemption by access rule",
      Map.of(
        "recipientId",
        data.recipientId(),
        "rewardId",
        data.id(),
        "mode",
        decision.mode().id(),
        "deniedBy",
        decision.deniedBy(),
        "requester",
        requester
      )
    );
  }

  public CompletableFuture<Void> addMedia(
    @Nullable String redemptionId,
    String mediaId,
    String url,
    String requester
  ) {
    final AddMediaRequest request = new AddMediaRequest(
      mediaId,
      url,
      requester,
      data.recipientId(),
      "twitch"
    );
    final CompletableFuture<AddMediaResponse> response;
    try {
      response = mediaRPC.add(request);
    } catch (RuntimeException e) {
      log.error(
        "Failed to add media from reward redemption",
        Map.of(
          "recipientId",
          data.recipientId(),
          "requester",
          requester,
          "error",
          Objects.toString(e.getMessage(), "")
        )
      );
      return handleFailure(redemptionId, e.getMessage());
    }
    return response
      .thenCompose(it -> {
        if (it.id() == null) {
          log.error(
            "Media service rejected add media request",
            Map.of(
              "recipientId",
              data.recipientId(),
              "requester",
              requester,
              "message",
              Objects.toString(it.message(), "")
            )
          );
          return handleFailure(redemptionId, it.message());
        }
        log.info(
          "Added media from reward redemption",
          Map.of(
            "recipientId",
            data.recipientId(),
            "requester",
            requester,
            "mediaId",
            it.id(),
            "message",
            Objects.toString(it.message(), "")
          )
        );
        return CompletableFuture.<Void>completedFuture(null);
      })
      .exceptionallyCompose(failure -> {
        log.error(
          "Failed to add media from reward redemption",
          Map.of(
            "recipientId",
            data.recipientId(),
            "requester",
            requester,
            "error",
            Objects.toString(failureReason(failure), "")
          )
        );
        return handleFailure(redemptionId, failureReason(failure));
      });
  }

  public CompletableFuture<Void> denyRedemption(
    @Nullable String redemptionId,
    String requester,
    String reason
  ) {
    final CompletableFuture<Void> refunded = returnRedemption(
      redemptionId,
      "Returned reward redemption denied by access rule"
    );
    final var unusedChat = refunded.whenComplete((ignored, failure) -> {
      final var unusedNotification = sendDenialChatMessage(requester, reason);
    });
    return refunded;
  }

  private CompletableFuture<Void> handleFailure(
    @Nullable String redemptionId,
    @Nullable String reason
  ) {
    final CompletableFuture<Void> refunded = returnRedemption(
      redemptionId,
      "Returned reward redemption after failed media request"
    );
    final var unusedChat = refunded.whenComplete((ignored, failure) -> {
      final var unusedNotification = sendFailureChatMessage(reason);
    });
    return refunded;
  }

  private CompletableFuture<Void> sendFailureChatMessage(
    @Nullable String reason
  ) {
    return sendChatMessage(
      failureChatMessage(reason),
      "Failed to send chat message about failed media request"
    );
  }

  private CompletableFuture<Void> sendDenialChatMessage(
    String requester,
    String reason
  ) {
    return sendChatMessage(
      denialChatMessage(requester, reason),
      "Failed to send chat message about denied reward redemption"
    );
  }

  private CompletableFuture<Void> sendChatMessage(
    String content,
    String logMessage
  ) {
    try {
      return account
        .chat()
        .send(content)
        .thenAccept(response -> {
          if (response != null && response.error() != null) {
            log.error(
              logMessage,
              Map.of(
                "recipientId",
                data.recipientId(),
                "error",
                response.error(),
                "message",
                Objects.toString(response.message(), "")
              )
            );
          }
        })
        .exceptionally(failure -> {
          log.error(
            logMessage + ": recipientId=" + data.recipientId(),
            asException(failure)
          );
          return null;
        });
    } catch (RuntimeException e) {
      log.error(logMessage + ": recipientId=" + data.recipientId(), e);
      return CompletableFuture.completedFuture(null);
    }
  }

  private CompletableFuture<Void> returnRedemption(
    @Nullable String redemptionId,
    String returnLogMessage
  ) {
    if (redemptionId == null) {
      log.warn(
        "Cannot return reward redemption without redemption id",
        Map.of("recipientId", data.recipientId(), "rewardId", data.id())
      );
      return CompletableFuture.completedFuture(null);
    }
    final CompletableFuture<Void> cancellation;
    try {
      cancellation = twitch.cancelRedemption(
        data.recipientId(),
        data.refreshTokenId(),
        account.twitchId(),
        data.id(),
        redemptionId
      );
    } catch (RuntimeException e) {
      log.error(
        "Failed to return reward redemption: recipientId=" +
        data.recipientId() +
        ", redemptionId=" +
        redemptionId,
        e
      );
      return CompletableFuture.completedFuture(null);
    }
    return cancellation
      .thenAccept(ignored ->
        log.info(
          returnLogMessage,
          Map.of(
            "recipientId",
            data.recipientId(),
            "rewardId",
            data.id(),
            "redemptionId",
            redemptionId
          )
        )
      )
      .exceptionally(failure -> {
        log.error(
          "Failed to return reward redemption: recipientId=" +
          data.recipientId() +
          ", redemptionId=" +
          redemptionId,
          asException(failure)
        );
        return null;
      });
  }

  private static Exception asException(Throwable failure) {
    return failure instanceof Exception exception
      ? exception
      : new RuntimeException(failure);
  }

  private static @Nullable String failureReason(Throwable failure) {
    if (
      failure instanceof CompletionException ||
      failure instanceof ExecutionException
    ) {
      final Throwable cause = failure.getCause();
      if (cause != null) {
        return cause.getMessage();
      }
    }
    return failure.getMessage();
  }

  private static String failureChatMessage(@Nullable String reason) {
    var detail = Optional.ofNullable(reason)
      .map(String::strip)
      .filter(it -> !it.isEmpty())
      .orElse(UNKNOWN_FAILURE);
    var message = "Не удалось добавить медиа: " + detail;
    return message.length() <= MAX_CHAT_MESSAGE_LENGTH
      ? message
      : message.substring(0, MAX_CHAT_MESSAGE_LENGTH);
  }

  private static String denialChatMessage(String requester, String reason) {
    var message =
      requester.strip() +
      ", награда недоступна: " +
      reason +
      ". Баллы возвращены.";
    return message.length() <= MAX_CHAT_MESSAGE_LENGTH
      ? message
      : message.substring(0, MAX_CHAT_MESSAGE_LENGTH);
  }
}
