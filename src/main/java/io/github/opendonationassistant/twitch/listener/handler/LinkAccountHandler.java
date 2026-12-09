package io.github.opendonationassistant.twitch.listener.handler;

import io.github.opendonationassistant.events.AbstractMessageHandler;
import io.github.opendonationassistant.events.twitch.TwitchFacade;
import io.github.opendonationassistant.twitch.events.NewTwitchToken;
import io.github.opendonationassistant.twitch.repository.TwitchAccountRepository;
import io.micronaut.serde.ObjectMapper;
import io.micronaut.serde.annotation.Serdeable;
import jakarta.inject.Singleton;
import java.io.IOException;

@Singleton
public class LinkAccountHandler
  extends AbstractMessageHandler<LinkAccountHandler.LinkTwitchAccount> {

  private final TwitchAccountRepository repository;
  private final TwitchFacade facade;

  public LinkAccountHandler(
    ObjectMapper mapper,
    TwitchAccountRepository repository,
    TwitchFacade facade
  ) {
    super(mapper);
    this.repository = repository;
    this.facade = facade;
  }

  @Override
  public void handle(LinkTwitchAccount command) throws IOException {
    repository.create(
      command.recipientId(),
      command.twitchId(),
      command.twitchLogin(),
      command.refreshTokenId()
    );
    facade
      .sendEvent(
        new NewTwitchToken(
          command.recipientId(),
          command.twitchId(),
          command.twitchLogin(),
          command.refreshTokenId()
        )
      )
      .join();
  }

  @Serdeable
  public static record LinkTwitchAccount(
    String recipientId,
    String twitchId,
    String twitchLogin,
    String refreshTokenId
  ) {}
}
