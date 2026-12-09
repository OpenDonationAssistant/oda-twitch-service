package io.github.opendonationassistant.twitch.listener.handler;

import io.github.opendonationassistant.commons.logging.ODALogger;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.micronaut.rabbitmq.annotation.Queue;
import io.micronaut.rabbitmq.annotation.RabbitListener;
import io.micronaut.serde.annotation.Serdeable;
import jakarta.inject.Inject;
import java.util.Map;
import org.jspecify.annotations.Nullable;

@RabbitListener(executor = "followers-listener")
public class FollowersCountHandler {

  private final ODALogger log = new ODALogger(this);
  public static final String QUEUE_NAME = "twitch.followers";
  public static final io.github.opendonationassistant.rabbit.Queue QUEUE =
    new io.github.opendonationassistant.rabbit.Queue(QUEUE_NAME);
  public static final String BINDING = "twitch.followers";

  private final TwitchClient twitch;

  @Inject
  public FollowersCountHandler(TwitchClient twitch) {
    this.twitch = twitch;
  }

  @Queue(QUEUE_NAME)
  public FollowersCountResponse handle(FollowersCountRequest request) {
    try {
      var count = twitch
        .getFollowersCount(
          request.recipientId(),
          request.refreshTokenId(),
          request.broadcasterId()
        )
        .join();
      return new FollowersCountResponse(count, "");
    } catch (Exception e) {
      var errorMessage = deepestMessage(e);
      log.error(
        "Failed to get followers count",
        Map.of(
          "recipientId",
          request.recipientId(),
          "broadcasterId",
          request.broadcasterId(),
          "error",
          errorMessage
        ),
        e
      );
      return new FollowersCountResponse(null, errorMessage);
    }
  }

  private static String deepestMessage(Throwable failure) {
    @Nullable Throwable current = failure;
    @Nullable String message = null;
    while (current != null) {
      var currentMessage = current.getMessage();
      if (currentMessage != null) {
        message = currentMessage;
      }
      current = current.getCause();
    }
    return message == null ? "" : message;
  }

  @Serdeable
  public static record FollowersCountRequest(
    String recipientId,
    String refreshTokenId,
    String broadcasterId
  ) {}

  @Serdeable
  public static record FollowersCountResponse(
    @Nullable Integer followers,
    String message
  ) {}
}
