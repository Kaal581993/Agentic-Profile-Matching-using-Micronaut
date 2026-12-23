package com.airtribe.recruiter.entities;

import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public enum Recommendation {
    HIRE,
    BORDERLINE,
    NO_HIRE
}
