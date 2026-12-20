package com.javaprep.functionalstreams.allaboutlambdas.domain;

/** A student who may or may not have a teacher (teacher can be null). */
public record Student(String name, Teacher teacher) {
    public boolean hasTeacher() { return teacher != null; }
}
