package com.javaprep.functionalstreams.allaboutlambdas.domain;

/** An employee; {@code ratings} drives bonus eligibility in the Predicate examples. */
public record Employee(int id, String name, String department, String city,
                       boolean executive, boolean senior, int ratings, Manager manager) {

    public boolean isExecutive() { return executive; }
    public boolean isSenior()    { return senior; }

    @Override public String toString() { return name; }
}
