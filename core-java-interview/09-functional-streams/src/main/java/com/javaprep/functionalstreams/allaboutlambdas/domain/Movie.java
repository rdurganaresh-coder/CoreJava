package com.javaprep.functionalstreams.allaboutlambdas.domain;

import java.util.List;

/** A movie with an optional director and cast. */
public record Movie(String name, boolean classic, String director, List<Actor> actors) {

    public Movie {
        actors = List.copyOf(actors);                       // defensive copy: records are only shallowly immutable
    }

    public Movie(String name) { this(name, false, "", List.of()); }

    public Movie(String name, boolean classic, String director) { this(name, classic, director, List.of()); }

    public Movie(String name, List<Actor> actors) { this(name, false, "", actors); }
}
