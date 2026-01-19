package com.lhamacorp.lhamachat.context;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class UserContext {

    private String id;
    private String username;
    private List<String> roles;

}
