package io.github.opendonationassistant.integration.media;

import io.github.opendonationassistant.events.media.MediaRPC.AddMediaRequest;
import io.github.opendonationassistant.events.media.MediaRPC.AddMediaResponse;
import io.micronaut.rabbitmq.annotation.Binding;
import io.micronaut.rabbitmq.annotation.RabbitClient;
import io.micronaut.rabbitmq.annotation.RabbitProperty;
import java.util.concurrent.CompletableFuture;

@RabbitClient("rpc")
@RabbitProperty(name = "replyTo", value = "amq.rabbitmq.reply-to")
public interface MediaRPC {
  @Binding("media.add")
  CompletableFuture<AddMediaResponse> add(AddMediaRequest request);
}
