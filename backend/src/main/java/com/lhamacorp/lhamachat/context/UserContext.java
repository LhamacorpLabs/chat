package com.lhamacorp.lhamachat.context;

import java.util.List;

public record UserContext(String id, String username, List<String> roles) {
}
