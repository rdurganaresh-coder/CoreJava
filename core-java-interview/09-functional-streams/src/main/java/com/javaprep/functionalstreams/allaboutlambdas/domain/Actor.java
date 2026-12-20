package com.javaprep.functionalstreams.allaboutlambdas.domain;

/** An actor in a movie's cast. */
public record Actor(String name) {
    @Override public String toString() { return name; }
}
