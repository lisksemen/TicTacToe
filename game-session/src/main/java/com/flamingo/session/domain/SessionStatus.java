package com.flamingo.session.domain;

public enum SessionStatus {
    /** Session created, simulation not started. */
    CREATED,
    /** Simulation in progress. */
    RUNNING,
    /** Engine reported a terminal status; simulation finished cleanly. */
    FINISHED,
    /** Simulation aborted due to repeated client errors or Engine outage. */
    FAILED
}
