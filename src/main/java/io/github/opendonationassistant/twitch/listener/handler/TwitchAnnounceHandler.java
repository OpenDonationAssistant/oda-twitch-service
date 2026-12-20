package io.github.opendonationassistant.twitch.listener.handler;

import io.github.opendonationassistant.events.AbstractMessageHandler;
import io.github.opendonationassistant.events.twitch.TwitchCommand;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.micronaut.serde.ObjectMapper;
import io.micronaut.validation.Validated;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.Valid;
import java.io.IOException;

@Singleton
@Validated
public class TwitchAnnounceHandler
  extends AbstractMessageHandler<TwitchCommand.TwitchAnnounceCommand> {

  private final TwitchClient twitch;

  @Inject
  public TwitchAnnounceHandler(ObjectMapper mapper, TwitchClient twitch) {
    super(mapper);
    this.twitch = twitch;
  }

  @Override
  public void handle(@Valid TwitchCommand.TwitchAnnounceCommand message)
    throws IOException {
    twitch
      .sendAnnouncement(
        message.recipientId(),
        message.senderRefreshTokenId(),
        message.recipientTwitchId(),
        message.moderatorTwitchId(),
        message.message(),
        message.color()
      )
      .join();
  }
}
