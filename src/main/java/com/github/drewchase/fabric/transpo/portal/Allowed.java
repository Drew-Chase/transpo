package com.github.drewchase.fabric.transpo.portal;

/** Who may enter a portal. */
public enum Allowed {
    PLAYERS("players"), BOTH("both"), ENTITIES("entities");

    private final String id;

    Allowed(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Allowed fromId(String id) {
        for (Allowed allowed : values()) {
            if (allowed.id.equals(id)) return allowed;
        }
        return BOTH;
    }
}
