package com.semiheren.lorecaravan.wiki.internal.exception;

/** A wiki rule prevents the action (for example the revision was already reviewed). Carries a message key. */
public class WikiException extends RuntimeException {

    private final String messageKey;

    public WikiException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String getMessageKey() {
        return messageKey;
    }
}
