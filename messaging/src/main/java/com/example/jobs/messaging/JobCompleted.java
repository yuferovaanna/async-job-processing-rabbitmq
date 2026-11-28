package com.example.jobs.messaging;

import java.time.Instant;
import java.util.UUID;

public record JobCompleted(UUID id, String result, Instant completedAt) {
}
