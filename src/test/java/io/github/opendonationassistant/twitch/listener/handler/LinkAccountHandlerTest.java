package io.github.opendonationassistant.twitch.listener.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.opendonationassistant.events.twitch.TwitchCommand;
import io.github.opendonationassistant.events.twitch.TwitchFacade;
import io.github.opendonationassistant.events.twitch.events.NewTwitchToken;
import io.github.opendonationassistant.twitch.repository.TwitchAccountRepository;
import io.micronaut.serde.ObjectMapper;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

public class LinkAccountHandlerTest {

  private TwitchAccountRepository repository;
  private TwitchFacade facade;
  private LinkAccountHandler handler;

  @BeforeEach
  public void setUp() {
    repository = mock(TwitchAccountRepository.class);
    facade = mock(TwitchFacade.class);
    when(facade.sendEvent(any())).thenReturn(
      CompletableFuture.completedFuture(null)
    );
    handler = new LinkAccountHandler(
      mock(ObjectMapper.class),
      repository,
      facade
    );
  }

  private static TwitchCommand.LinkTwitchAccount command() {
    return new TwitchCommand.LinkTwitchAccount(
      "rec",
      "tw-1",
      "login",
      "rt-1"
    );
  }

  @Test
  public void createsAccountFromCommand() throws IOException {
    handler.handle(command());

    verify(repository).create("rec", "tw-1", "login", "rt-1");
  }

  @Test
  public void publishesNewTwitchTokenAfterCreate() throws IOException {
    handler.handle(command());

    var published = ArgumentCaptor.forClass(Object.class);
    var order = inOrder(repository, facade);
    order.verify(repository).create("rec", "tw-1", "login", "rt-1");
    order.verify(facade).sendEvent(published.capture());
    assertEquals(
      new NewTwitchToken("rec", "tw-1", "login", "rt-1"),
      assertInstanceOf(NewTwitchToken.class, published.getValue())
    );
  }
}
