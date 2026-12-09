package io.github.opendonationassistant.twitch.repository;

import io.micronaut.data.annotation.Id;
import io.micronaut.data.annotation.MappedEntity;
import io.micronaut.data.annotation.MappedProperty;
import io.micronaut.data.model.DataType;
import io.micronaut.serde.annotation.Serdeable;

@Serdeable
@MappedEntity("reward")
public record TwitchRewardData(
  @Id @MappedProperty(value = "id") String id,
  @MappedProperty(value = "recipient_id") String recipientId,
  @MappedProperty(value = "refresh_token_id", type = DataType.UUID)
  String refreshTokenId,
  @MappedProperty(type = DataType.UUID) String widgetId,
  @MappedProperty("type") String type,
  @MappedProperty(value = "allow_rule", type = DataType.JSON)
  RewardAccessRuleData allowRule
) {
  public TwitchRewardData(
    String id,
    String recipientId,
    String refreshTokenId,
    String widgetId,
    String type
  ) {
    this(
      id,
      recipientId,
      refreshTokenId,
      widgetId,
      type,
      RewardAccessRuleData.allowingAll()
    );
  }
}
