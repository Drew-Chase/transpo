package com.github.drewchase.fabric.transpo.portal;

/** How a portal finds the other end. */
public enum Routing {
    /** Entrances lead to the one exit of the destination, and the exit leads back to where each traveler came from. */
    SHARED("shared"),
    /** Leads to the one portal picked for it, whichever way that portal leads itself. */
    PICKED("picked");

    private final String id;

    Routing(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public Routing next() {
        return this == SHARED ? PICKED : SHARED;
    }

    public static Routing fromId(String id) {
        return PICKED.id.equals(id) ? PICKED : SHARED;
    }
}
