package com.example.jobs.worker;

import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.example.jobs.messaging.ConfirmedPublisher;
import com.example.jobs.messaging.JobCompleted;
import com.example.jobs.messaging.JobRequested;
import com.example.jobs.messaging.RabbitConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
public class JobWorker {
    private static final Logger log = LoggerFactory.getLogger(JobWorker.class);

    private final ConfirmedPublisher publisher;
    private final long ackDelayMs;
    private final Map<UUID, JobCompleted> completed = new HashMap<>();

    public JobWorker(ConfirmedPublisher publisher, @Value("${jobs.ack-delay-ms:0}") long ackDelayMs) {
        this.publisher = publisher;
        this.ackDelayMs = ackDelayMs;
    }

    @RabbitListener(queues = RabbitConfig.TASKS, concurrency = "1", ackMode = "AUTO")
    public void process(JobRequested job, @Header(AmqpHeaders.REDELIVERED) boolean redelivered)
            throws InterruptedException {
        JobCompleted event = completed.get(job.id());
        if (event == null) {
            log.info("Processing job {} (redelivered={})", job.id(), redelivered);
            Thread.sleep(2_500);
            event = new JobCompleted(job.id(), job.text().toUpperCase(Locale.ROOT), Instant.now());
            completed.put(job.id(), event);
        } else {
            log.info("Reusing result for job {}", job.id());
        }

        publisher.send(RabbitConfig.RESULTS, event);
        log.info("Published result for job {}", job.id());
        if (ackDelayMs > 0) {
            Thread.sleep(ackDelayMs);
        }
    }
}
