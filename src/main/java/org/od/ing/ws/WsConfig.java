package org.od.ing.ws;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WsConfig implements WebSocketConfigurer {

    private final GameSocketHandler gameSocketHandler;
    private final String wsPath;

    public WsConfig(GameSocketHandler gameSocketHandler,
                    @Value("${app.ws-path:/ws}") String wsPath) {
        this.gameSocketHandler = gameSocketHandler;
        this.wsPath = wsPath;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(gameSocketHandler, wsPath);
    }
}