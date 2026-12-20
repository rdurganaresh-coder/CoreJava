package com.javaprep.functionalstreams.allaboutlambdas.domain;

/** A manager and the name of their personal assistant. */
public record Manager(String name, String personalAssistant) {
    public Manager(String name) { this(name, "PA of " + name); }
}
