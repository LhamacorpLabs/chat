package com.lhamacorp.lhamachat.api;

import com.lhamacorp.lhamachat.api.chat.ChatController;
import com.lhamacorp.lhamachat.client.AuthClient;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The browser and desktop clients call the API cross-origin with a bearer token. */
@WebMvcTest(ChatController.class)
class CorsTest {

    private static final String WEB_ORIGIN = "https://chat.lhamacorp.com";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthClient authClient;

    @MockitoBean
    private ChatService chatService;

    @BeforeEach
    void setUp() {
        when(authClient.current("Bearer token")).thenReturn(new UserContext("u1", "user", List.of("USER")));
        when(chatService.get()).thenReturn(List.of());
    }

    private MvcResult preflight(String origin, String method) throws Exception {
        return mvc.perform(options("/api/chats/c1")
                        .header("Origin", origin)
                        .header("Access-Control-Request-Method", method)
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Access-Control-Allow-Origin"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsStringIgnoringCase(method)))
                .andExpect(header().string("Access-Control-Allow-Headers", containsStringIgnoringCase("authorization")))
                .andReturn();
    }

    @Test
    void preflightAllowsEveryMethodTheClientsUse() throws Exception {
        for (String method : List.of("GET", "POST", "PUT", "DELETE")) {
            preflight(WEB_ORIGIN, method);
        }
    }

    @Test
    void preflightAllowsOtherOriginsSuchAsTheDesktopApp() throws Exception {
        preflight("app://chat", "GET");
    }

    @Test
    void authenticatedRequestCarriesAllowOrigin() throws Exception {
        mvc.perform(get("/api/chats").header("Origin", WEB_ORIGIN).header("Authorization", "Bearer token"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Access-Control-Allow-Origin"));
    }
}
