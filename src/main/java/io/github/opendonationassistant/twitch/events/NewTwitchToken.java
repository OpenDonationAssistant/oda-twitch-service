package io.github.opendonationassistant.twitch.events;

import io.github.opendonationassistant.events.HasRecipientId;
import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public record NewTwitchToken(
  String recipientId,
  String twitchId,
  String twitchLogin,
  String refreshTokenId
) implements HasRecipientId {}
