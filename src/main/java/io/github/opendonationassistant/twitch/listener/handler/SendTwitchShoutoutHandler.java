package io.github.opendonationassistant.twitch.listener.handler;

import io.github.opendonationassistant.commons.logging.ODALogger;
import io.github.opendonationassistant.events.AbstractMessageHandler;
import io.github.opendonationassistant.events.twitch.TwitchCommand;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.github.opendonationassistant.twitch.repository.TwitchAccountRepository;
import io.micronaut.serde.ObjectMapper;
import io.micronaut.validation.Validated;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Map;

@Singleton
@Validated
public class SendTwitchShoutoutHandler
  extends AbstractMessageHandler<TwitchCommand.TwitchShoutoutCommand> {

  private ODALogger log = new ODALogger(this);
  private final TwitchClient twitch;
  private final TwitchAccountRepository repository;

  @Inject
  public SendTwitchShoutoutHandler(
    ObjectMapper mapper,
    TwitchClient apiClient,
    TwitchAccountRepository repository
  ) {
    super(mapper);
    this.twitch = apiClient;
    this.repository = repository;
  }

  @Override
  public void handle(@Valid TwitchCommand.TwitchShoutoutCommand message)
    throws IOException {
    var account = repository.findByRecipientId(message.recipientId());
    if (account.isEmpty()) {
      log.warn(
        "Account not found",
        Map.of("recipientId", message.recipientId())
      );
      return;
    }
    var refreshTokenId = account.get().refreshTokenId();
    var twitchId = account.get().twitchId();
    twitch
      .sendShoutout(
        message.recipientId(),
        refreshTokenId,
        twitchId,
        message.targetTwitchId(),
        twitchId
      )
      .join();
  }
}
