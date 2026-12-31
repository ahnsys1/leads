package com.leads.platform.opportunity.infrastructure;

import com.leads.platform.auth.infrastructure.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Arrays;
import java.util.Map;

@Configuration
@EnableWebSocket
public class DiscussionWebSocketConfig implements WebSocketConfigurer {
    private final DiscussionWebSocketHandler handler;
    private final JwtService jwtService;
    private final String[] allowedOrigins;

    public DiscussionWebSocketConfig(DiscussionWebSocketHandler handler,
                                     JwtService jwtService,
                                     @Value("${app.cors.allowed-origins}") String allowedOrigins) {
        this.handler = handler;
        this.jwtService = jwtService;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/discussions")
                .addInterceptors(jwtHandshakeInterceptor())
                .setAllowedOrigins(allowedOrigins);
    }

    private HandshakeInterceptor jwtHandshakeInterceptor() {
        return new HandshakeInterceptor() {
            @Override
            public boolean beforeHandshake(ServerHttpRequest request,
                                           ServerHttpResponse response,
                                           WebSocketHandler wsHandler,
                                           Map<String, Object> attributes) {
                MultiValueMap<String, String> params = UriComponentsBuilder
                        .fromUri(request.getURI())
                        .build()
                        .getQueryParams();
                String token = params.getFirst("token");
                Map<String, Object> claims = jwtService.parseAndValidate(token);
                if (claims == null || claims.get("sub") == null) {
                    response.setStatusCode(HttpStatus.UNAUTHORIZED);
                    return false;
                }
                attributes.put("username", String.valueOf(claims.get("sub")));
                return true;
            }

            @Override
            public void afterHandshake(ServerHttpRequest request,
                                       ServerHttpResponse response,
                                       WebSocketHandler wsHandler,
                                       Exception exception) {
                // No-op
            }
        };
    }
}
