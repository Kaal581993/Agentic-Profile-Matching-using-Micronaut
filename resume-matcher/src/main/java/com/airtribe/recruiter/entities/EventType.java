package com.airtribe.recruiter.entities;

import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public enum EventType {
    NODE_START,
    NODE_END,
    TOOL_CALL,
    ERROR,
    SECURITY_BLOCK,
    VERIFICATION
}
