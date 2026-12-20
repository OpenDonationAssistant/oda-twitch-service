package io.github.opendonationassistant.twitch.listener.handler;

import io.github.opendonationassistant.events.AbstractMessageHandler;
import io.github.opendonationassistant.events.twitch.TwitchCommand;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.github.opendonationassistant.twitch.repository.TwitchWebhook;
import io.github.opendonationassistant.twitch.repository.TwitchWebhookRepository;
import io.micronaut.serde.ObjectMapper;
import io.micronaut.validation.Validated;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;

@Singleton
@Validated
public class UnsubscribeAllTwitchEventsHandler
  extends AbstractMessageHandler<
    TwitchCommand.UnsubscribeAllTwitchEventsCommand
  > {

  private final TwitchClient twitch;
  private final TwitchWebhookRepository webhookRepository;

  @Inject
  public UnsubscribeAllTwitchEventsHandler(
    ObjectMapper mapper,
    TwitchClient twitch,
    TwitchWebhookRepository webhookRepository
  ) {
    super(mapper);
    this.twitch = twitch;
    this.webhookRepository = webhookRepository;
  }

  @Override
  public void handle(
    @Valid TwitchCommand.UnsubscribeAllTwitchEventsCommand message
  ) throws IOException {
    webhookRepository
      .findByRecipientIdAndRefreshTokenId(
        message.recipientId(),
        message.refreshTokenId()
      )
      .ifPresent(webhook -> {
        CompletableFuture.allOf(
          webhook
            .subscriptionIds()
            .stream()
            .map(id -> twitch.deleteSubscription(ANY_STATUS, id))
            .toArray(CompletableFuture[]::new)
        ).join();
        webhookRepository.update(
          new TwitchWebhook(
            webhook.id(),
            webhook.recipientId(),
            webhook.twitchId(),
            webhook.refreshTokenId(),
            List.of()
          )
        );
      });
  }

  @Nullable
  private static final String ANY_STATUS = null;
}
