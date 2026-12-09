package io.github.opendonationassistant;

import io.github.opendonationassistant.commons.BlockingExecutor;
import io.github.opendonationassistant.rabbit.AMQPConfiguration;
import io.github.opendonationassistant.rabbit.AsyncTokenRPC;
import io.github.opendonationassistant.rabbit.Exchange;
import io.github.opendonationassistant.rabbit.RabbitClient;
import io.github.opendonationassistant.rabbit.TokenRPC;
import io.github.opendonationassistant.twitch.listener.CommandListener;
import io.github.opendonationassistant.twitch.listener.ConfigListener;
import io.github.opendonationassistant.twitch.listener.handler.FollowersCountHandler;
import io.micronaut.context.ApplicationContextBuilder;
import io.micronaut.context.ApplicationContextConfigurer;
import io.micronaut.context.annotation.ContextConfigurer;
import io.micronaut.context.annotation.Factory;
import io.micronaut.rabbitmq.connect.ChannelInitializer;
import io.micronaut.rabbitmq.connect.ChannelPool;
import io.micronaut.runtime.Micronaut;
import io.micronaut.serde.ObjectMapper;
import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.info.*;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import java.util.ArrayList;
import java.util.Map;

@OpenAPIDefinition(
  info = @Info(
    title = "oda-twitch-service",
    version = "0.1.0",
    license = @License(
      name = "AGPL-3.0",
      url = "https://www.gnu.org/licenses/agpl-3.0.en.html"
    )
  )
)
@Factory
public class Application {

  @ContextConfigurer
  public static class DefaultEnvironmentConfigurer
    implements ApplicationContextConfigurer {

    @Override
    public void configure(ApplicationContextBuilder builder) {
      builder.defaultEnvironments("standalone");
    }
  }

  public static void main(String[] args) {
    Micronaut.build(args).mainClass(Application.class).banner(false).start();
  }

  @Singleton
  public ChannelInitializer rabbitConfiguration() {
    var bindings = new ArrayList<Exchange>();
    bindings.add(
      Exchange.Exchange(
        "commands",
        Map.of(
          "command.LinkTwitchAccount",
          CommandListener.QUEUE,
          "command.SubscribeAllTwitchEventsCommand",
          CommandListener.QUEUE,
          "command.SubcribeTwitchEventsCommand",
          CommandListener.QUEUE,
          "command.UnsubscribeAllTwitchEventsCommand",
          CommandListener.QUEUE,
          "command.SendAndPinChatMessageCommand",
          CommandListener.QUEUE,
          "command.TwitchShoutoutCommand",
          CommandListener.QUEUE,
          "command.TwitchAnnounceCommand",
          CommandListener.QUEUE,
          "command.SendTwitchMessageCommand",
          CommandListener.QUEUE
        )
      )
    );
    bindings.add(ConfigListener.BINDING);
    bindings.add(Exchange.Exchange(Exchange.TWITCH, Map.of()));
    bindings.add(
      Exchange.Exchange(
        "rpc",
        Map.of(FollowersCountHandler.BINDING, FollowersCountHandler.QUEUE)
      )
    );
    return new AMQPConfiguration(bindings);
  }

  @Singleton
  @Named("commands")
  public RabbitClient commandsFacade(ChannelPool pool, ObjectMapper mapper) {
    return new RabbitClient(pool, mapper, "commands");
  }

  @Singleton
  public AsyncTokenRPC asyncTokenRpc(
    TokenRPC tokenRPC,
    BlockingExecutor blockingExecutor
  ) {
    return new AsyncTokenRPC(tokenRPC, blockingExecutor);
  }
}
