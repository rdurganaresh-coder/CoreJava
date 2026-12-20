package com.javaprep.functionalstreams.allaboutlambdas.domain;

/** A book looked up by ISBN. */
public record Book(String isbn, String title, String author) {
    public Book(String isbn) { this(isbn, "All About Lambdas", "Madhusudhan Konda"); }
}
