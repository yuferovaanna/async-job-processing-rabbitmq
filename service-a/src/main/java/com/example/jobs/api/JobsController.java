package com.example.jobs.api;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.example.jobs.messaging.ConfirmedPublisher;
import com.example.jobs.messaging.JobCompleted;
import com.example.jobs.messaging.JobRequested;
import com.example.jobs.messaging.RabbitConfig;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/jobs")
public class JobsController {
    private static final Logger log = LoggerFactory.getLogger(JobsController.class);

    private final ConfirmedPublisher publisher;
    private final ConcurrentHashMap<UUID, JobView> jobs = new ConcurrentHashMap<>();

    public JobsController(ConfirmedPublisher publisher) {
        this.publisher = publisher;
    }

    @PostMapping
    public ResponseEntity<JobView> submit(@RequestBody JobInput input) {
        if (input.text() == null || input.text().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "text must not be blank");
        }

        UUID id = UUID.randomUUID();
        var accepted = new JobView(id, Status.ACCEPTED, null, null);
        jobs.put(id, accepted);
        try {
            publisher.send(RabbitConfig.TASKS, new JobRequested(id, input.text()));
        } catch (AmqpException e) {
            jobs.remove(id);
            log.warn("Could not confirm task {}", id, e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "RabbitMQ unavailable", e);
        }

        return ResponseEntity.accepted().location(URI.create("/jobs/" + id)).body(accepted);
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobView> get(@PathVariable UUID id) {
        return ResponseEntity.ofNullable(jobs.get(id));
    }

    @RabbitListener(queues = RabbitConfig.RESULTS)
    public void complete(JobCompleted event) {
        jobs.computeIfPresent(event.id(), (id, current) -> {
            if (current.status() == Status.DONE) {
                return current;
            }
            return new JobView(id, Status.DONE, event.result(), event.completedAt());
        });
    }

    public record JobInput(String text) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record JobView(UUID id, Status status, String result, Instant completedAt) {
    }

    public enum Status {
        ACCEPTED, DONE
    }
}
