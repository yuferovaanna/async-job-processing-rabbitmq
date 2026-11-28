package com.example.jobs.messaging;

import java.util.UUID;

public record JobRequested(UUID id, String text) {
}
