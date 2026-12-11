package com.semiheren.lorecaravan.engagement.internal.exception;

/** Business rule violation while commenting. Controllers translate the reason into a message. */
public class EngagementException extends RuntimeException {

    public enum Reason {
        EMPTY_BODY("comments.error.empty"),
        BODY_TOO_LONG("comments.error.toolong");

        private final String messageKey;

        Reason(String messageKey) {
            this.messageKey = messageKey;
        }

        public String messageKey() {
            return messageKey;
        }
    }

    private final Reason reason;

    public EngagementException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
