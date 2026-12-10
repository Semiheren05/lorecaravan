package com.semiheren.lorecaravan.shared.media;

/** The uploaded file is not an acceptable image. {@code messageKey} is an i18n key. */
public class InvalidMediaException extends RuntimeException {

    private final String messageKey;

    public InvalidMediaException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String getMessageKey() {
        return messageKey;
    }
}
