package com.lhamacorp.lhamachat.context;

import com.lhamacorp.lhamachat.client.AuthClient;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ServiceContextFilterTest {

    private final AuthClient authClient = mock(AuthClient.class);
    private final ServiceContextFilter filter = new ServiceContextFilter(authClient);

    private MockHttpServletResponse run(String path, FilterChain chain) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void actuatorAndMqttHooksSkipAuthentication() throws Exception {
        for (String path : new String[]{"/actuator", "/actuator/health", "/api/mqtt/auth"}) {
            FilterChain chain = mock(FilterChain.class);
            run(path, chain);
            verify(chain).doFilter(any(), any());
        }
    }

    @Test
    void pathsThatOnlyContainActuatorRequireAuthentication() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletResponse response = run("/api/chats/c1/messages/actuator", chain);

        assertEquals(401, response.getStatus());
        verify(chain, never()).doFilter(any(), any());
    }
}
