package com.javaprep.functionalstreams.allaboutlambdas.domain;

/** A trade, the main example type of the book. Big = quantity above one million. */
public record Trade(int id, String instrument, int quantity, String status) {

    public static final int ONE_MILLION = 1_000_000;

    public boolean isBigTrade()       { return quantity > ONE_MILLION; }
    public boolean isNew()            { return "NEW".equals(status); }
    public boolean isPending()        { return "PENDING".equals(status); }
    public boolean isCancelledTrade() { return "CANCEL".equals(status); }
}
