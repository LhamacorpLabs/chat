package com.lhamacorp.lhamachat.client;

import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.exception.UnauthorizedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpStatus.OK;

@Component
public class AuthClient {

    private final RestTemplate rest;
    private final String baseUrl;

    public AuthClient(RestTemplate rest, @Value("${auth.api}") String baseUrl) {
        this.rest = rest;
        this.baseUrl = baseUrl;
    }

    @Cacheable(value = "current", key = "#token")
    public UserContext current(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.add("Authorization", token);

        HttpEntity<Map<String, String>> entity = new HttpEntity<>(null, headers);

        try {
            ResponseEntity<UserContext> response = rest.exchange(baseUrl + "/users/current", GET, entity, UserContext.class);

            if (response.getStatusCode() == OK) {
                return response.getBody();
            } else {
                throw new UnauthorizedException("Unexpected response status: " + response.getStatusCode());
            }
        } catch (HttpClientErrorException e) {
            throw new UnauthorizedException("Error: " + e.getStatusCode() + " - " + e.getResponseBodyAsString());
        } catch (Exception e) {
            throw new UnauthorizedException("An error occurred: " + e.getMessage());
        }
    }

}
