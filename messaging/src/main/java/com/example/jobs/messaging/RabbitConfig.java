package com.example.jobs.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration(proxyBeanMethods = false)
@Import(ConfirmedPublisher.class)
public class RabbitConfig {
    public static final String TASKS = "tasks";
    public static final String RESULTS = "results";

    @Bean
    Declarables jobQueues() {
        return new Declarables(
                QueueBuilder.durable(TASKS).build(),
                QueueBuilder.durable(RESULTS).build()
        );
    }

    @Bean
    Jackson2JsonMessageConverter messageConverter(ObjectMapper mapper) {
        return new Jackson2JsonMessageConverter(mapper, "com.example.jobs.messaging");
    }
}
