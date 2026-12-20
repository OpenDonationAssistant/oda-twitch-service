package io.github.opendonationassistant.twitch.listener.handler;

import io.github.opendonationassistant.commons.logging.ODALogger;
import io.github.opendonationassistant.events.AbstractMessageHandler;
import io.github.opendonationassistant.events.twitch.TwitchCommand;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.DataWrapper;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageResponse;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.github.opendonationassistant.twitch.repository.TwitchAccountRepository;
import io.micronaut.serde.ObjectMapper;
import io.micronaut.validation.Validated;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Singleton
@Validated
public class SendAndPinChatMessageHandler
  extends AbstractMessageHandler<TwitchCommand.SendAndPinChatMessageCommand> {

  private ODALogger log = new ODALogger(this);
  private final TwitchClient twitch;
  private final TwitchAccountRepository repository;

  @Inject
  public SendAndPinChatMessageHandler(
    ObjectMapper mapper,
    TwitchClient twitch,
    TwitchAccountRepository repository
  ) {
    super(mapper);
    this.twitch = twitch;
    this.repository = repository;
  }

  @Override
  public void handle(@Valid TwitchCommand.SendAndPinChatMessageCommand message)
    throws IOException {
    final var account = repository.findByRefreshTokenId(
      message.senderRefreshTokenId()
    );
    if (account.isEmpty()) {
      log.warn(
        "Account not found",
        Map.of("refreshTokenId", message.senderRefreshTokenId())
      );
      return;
    }

    try {
      final DataWrapper<List<SendChatMessageResponse>> sendResponse = twitch
        .sendChatMessage(
          message.recipientId(),
          message.senderRefreshTokenId(),
          new SendChatMessageRequest(
            message.recipientTwitchId(),
            account.get().twitchId(),
            message.message()
          )
        )
        .join();

      log.debug("sendResponse", Map.of("response", sendResponse));
      if (sendResponse.error() != null) {
        log.error(
          "Failed to send message",
          Map.of(
            "recipientId",
            message.recipientId(),
            "senderRefreshTokenId",
            message.senderRefreshTokenId(),
            "recipientTwitchId",
            message.recipientTwitchId(),
            "message",
            message.message(),
            "error",
            sendResponse.error(),
            "errorMessage",
            Optional.ofNullable(sendResponse.message()).orElse("")
          )
        );
      }
      if (sendResponse.data() == null || sendResponse.data().isEmpty()) {
        return;
      }
      var sent = sendResponse.data().getFirst();
      if (!sent.isSent()) {
        return;
      }
      var pinResponse = twitch
        .pinChatMessage(
          message.recipientId(),
          message.senderRefreshTokenId(),
          message.recipientTwitchId(),
          account.get().twitchId(),
          sent.messageId(),
          null
        )
        .join();
      if (pinResponse.error() != null) {
        log.error(
          "Failed to pin message",
          Map.of(
            "recipientId",
            message.recipientId(),
            "senderRefreshTokenId",
            message.senderRefreshTokenId(),
            "recipientTwitchId",
            message.recipientTwitchId(),
            "message",
            message.message(),
            "error",
            pinResponse.error(),
            "errorMessage",
            Optional.ofNullable(pinResponse.message()).orElse("")
          )
        );
      }
    } catch (Exception e) {
      log.error(
        "Failed to execute SendAndPinChatMessageCommand",
        Map.of(
          "recipientId",
          message.recipientId(),
          "senderRefreshTokenId",
          message.senderRefreshTokenId(),
          "recipientTwitchId",
          message.recipientTwitchId(),
          "message",
          message.message(),
          "error",
          Objects.toString(e.getMessage(), "")
        )
      );
    }
  }
}
