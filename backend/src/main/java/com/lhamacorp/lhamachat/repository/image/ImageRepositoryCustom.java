package com.lhamacorp.lhamachat.repository.image;

public interface ImageRepositoryCustom {

    /** Links an image to a message, only if {@code userId} uploaded it and it isn't linked yet. */
    void attach(String imageId, String chatId, String messageId, String userId);

}
