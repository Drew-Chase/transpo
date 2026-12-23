package com.github.drewchase.fabric.transpo.transfer;

public enum TransferType {
    ITEM("item"),
    FLUID("fluid"),
    ENERGY("energy");

    private final String id;

    TransferType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static TransferType fromId(String id) {
        for (TransferType type : values()) {
            if (type.id.equals(id)) return type;
        }
        return ITEM;
    }
}
