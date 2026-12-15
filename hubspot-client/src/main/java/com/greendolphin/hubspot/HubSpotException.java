package com.greendolphin.hubspot;

/** Failure talking to HubSpot. Never carries tokens or response bodies. */
public class HubSpotException extends RuntimeException {
    public enum Kind { AUTH, RATE_LIMIT, NOT_FOUND, CLIENT, SERVER, IO }

    private final int status;
    private final Kind kind;
    private String category;

    public HubSpotException(Kind kind, int status, String message) {
        super(message);
        this.kind = kind;
        this.status = status;
    }

    public HubSpotException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.status = -1;
    }

    public int status() {
        return status;
    }

    /** HubSpot's error category (for example CONFLICT), only when it is a short upper-case code; never message text. */
    public String category() {
        return category;
    }

    HubSpotException withCategory(String c) {
        this.category = c;
        return this;
    }

    public Kind kind() {
        return kind;
    }

    static Kind kindFor(int status) {
        if (status == 401 || status == 403) return Kind.AUTH;
        if (status == 404) return Kind.NOT_FOUND;
        if (status == 429) return Kind.RATE_LIMIT;
        return status >= 500 ? Kind.SERVER : Kind.CLIENT;
    }
}
