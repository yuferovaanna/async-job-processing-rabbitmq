package com.example.jobs.messaging;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

public class ConfirmedPublisher {
    private final RabbitTemplate rabbit;

    public ConfirmedPublisher(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    public void send(String queue, Object payload) {
        var correlation = new CorrelationData();
        rabbit.convertAndSend("", queue, payload, message -> {
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            return message;
        }, correlation);

        try {
            var confirm = correlation.getFuture().get(3, TimeUnit.SECONDS);
            if (correlation.getReturned() != null) {
                throw new AmqpException("Message was not routed to " + queue);
            }
            if (!confirm.isAck()) {
                throw new AmqpException("Publish to " + queue + " rejected: " + confirm.getReason());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AmqpException("Publish interrupted", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new AmqpException("No publish confirmation from RabbitMQ", e);
        }
    }
}
