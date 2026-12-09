package io.github.opendonationassistant.twitch.webhook;

import io.github.opendonationassistant.commons.logging.ODALogger;
import io.github.opendonationassistant.twitch.repository.RewardAccessDecision;
import io.github.opendonationassistant.twitch.repository.RewardAccessRule;
import io.github.opendonationassistant.twitch.repository.TwitchReward;
import jakarta.inject.Singleton;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;

@Singleton
public class ChannelPointsRedemptionHandler implements TwitchEventHandler {

  private final ODALogger log = new ODALogger(this);

  @Override
  public boolean canHandle(String type) {
    return "channel.channel_points_custom_reward_redemption.add".equals(type);
  }

  @Override
  public CompletableFuture<?> handle(EventContext context) {
    return context
      .event()
      .map(it -> handle(context, it))
      .orElseGet(() -> CompletableFuture.completedFuture(null));
  }

  private CompletableFuture<?> handle(
    EventContext context,
    TwitchEventsWebhook.Event event
  ) {
    var reward = event.reward();
    var userInput = event.userInput();
    var userName = event.userName();
    if (reward == null || userInput == null || userName == null) {
      return CompletableFuture.completedFuture(null);
    }
    return context
      .account()
      .reward("music")
      .thenCompose(it ->
        it
          .filter(r -> r.data().id().equals(reward.id()))
          .map(r ->
            r
              .accessRule()
              .evaluate(
                new RewardAccessRule.Redeemer(
                  event.broadcasterId(),
                  event.userId(),
                  event.userLogin(),
                  userName
                )
              )
              .thenCompose(decision ->
                decision.allowed()
                  ? r.addMedia(
                    event.id(),
                    mediaId(context.messageId()),
                    userInput,
                    userName
                  )
                  : deny(context, r, event.id(), decision, userName)
              )
          )
          .orElseGet(() -> CompletableFuture.<Void>completedFuture(null))
      );
  }

  private CompletableFuture<Void> deny(
    EventContext context,
    TwitchReward reward,
    @Nullable String redemptionId,
    RewardAccessDecision decision,
    String requester
  ) {
    log.info(
      "Denied reward redemption by access rule",
      Map.of(
        "recipientId",
        context.account().recipientId(),
        "rewardId",
        reward.data().id(),
        "mode",
        decision.mode().id(),
        "deniedBy",
        decision.deniedBy(),
        "requester",
        requester
      )
    );
    return reward.denyRedemption(
      redemptionId,
      requester,
      decision.reason()
    );
  }

  private static String mediaId(@Nullable String messageId) {
    if (messageId == null || messageId.isBlank()) {
      return UUID.randomUUID().toString();
    }
    return UUID.nameUUIDFromBytes(
      messageId.getBytes(StandardCharsets.UTF_8)
    ).toString();
  }
}
