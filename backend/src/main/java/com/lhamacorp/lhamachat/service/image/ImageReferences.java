package com.lhamacorp.lhamachat.service.image;

import java.util.LinkedHashSet;
import java.util.Set;

/** Images aren't separate fields of a message; they are referenced as "image:&lt;id&gt;" lines. */
public final class ImageReferences {

    private static final String PREFIX = "image:";

    private ImageReferences() {
    }

    public static Set<String> in(String content) {
        Set<String> ids = new LinkedHashSet<>();
        content.lines()
                .map(String::trim)
                .filter(line -> line.startsWith(PREFIX))
                .map(line -> line.substring(PREFIX.length()).trim())
                .filter(id -> !id.isEmpty())
                .forEach(ids::add);
        return ids;
    }

}
