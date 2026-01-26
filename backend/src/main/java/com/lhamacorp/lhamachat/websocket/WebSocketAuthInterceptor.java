package com.lhamacorp.lhamachat.websocket;

import com.lhamacorp.lhamachat.client.AuthClient;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.exception.UnauthorizedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Component
public class WebSocketAuthInterceptor implements HandshakeInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketAuthInterceptor.class);

    private final AuthClient authClient;

    public WebSocketAuthInterceptor(AuthClient authClient) {
        this.authClient = authClient;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) throws Exception {
        String query = request.getURI().getQuery();
        String token = null;

        if (query != null) {
            String[] params = query.split("&");
            for (String param : params) {
                String[] keyValue = param.split("=", 2);
                if (keyValue.length == 2 && "token".equals(keyValue[0])) {
                    token = URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8);
                    break;
                }
            }
        }

        if (token == null || token.isBlank()) {
            logger.warn("WebSocket connection rejected: missing token in query params");
            return false;
        }

        try {
            // Validate token and get user info from auth service
            UserContext user = authClient.current("Bearer " + token);

            if (user == null) {
                logger.warn("WebSocket connection rejected: invalid token");
                return false;
            }

            // Store user info in session attributes for later use
            attributes.put("userId", user.id());
            attributes.put("username", user.username());
            attributes.put("roles", user.roles());

            logger.debug("WebSocket connection accepted for user: {} ({})", user.username(), user.id());
            return true;

        } catch (UnauthorizedException e) {
            logger.warn("WebSocket connection rejected: {}", e.getMessage());
            return false;
        } catch (Exception e) {
            logger.error("WebSocket authentication error: {}", e.getMessage(), e);
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                              WebSocketHandler wsHandler, Exception exception) {
        // Nothing to do after handshake
    }
}
