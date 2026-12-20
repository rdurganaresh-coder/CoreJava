package com.javaprep.functionalstreams.allaboutlambdas.domain;

/** A hospital patient; serious when the factor is above 3. */
public record Patient(long id, int seriousFactor) {
    public Patient(long id) { this(id, 0); }
    public boolean isSerious() { return seriousFactor > 3; }
}
