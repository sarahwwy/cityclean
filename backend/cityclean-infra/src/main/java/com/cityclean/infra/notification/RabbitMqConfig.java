package com.cityclean.infra.notification;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqConfig {

    public static final String EVENTS_EXCHANGE = "cityclean.events.exchange";
    public static final String NOTIFICATION_QUEUE = "cityclean.notification.queue";
    public static final String NOTIFICATION_ROUTING_PATTERN = "notify.#";

    @Bean
    public TopicExchange citycleanEventsExchange() {
        return ExchangeBuilder.topicExchange(EVENTS_EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue notificationQueue() {
        return QueueBuilder.durable(NOTIFICATION_QUEUE).build();
    }

    @Bean
    public Binding notificationBinding(Queue notificationQueue, TopicExchange citycleanEventsExchange) {
        return BindingBuilder.bind(notificationQueue).to(citycleanEventsExchange).with(NOTIFICATION_ROUTING_PATTERN);
    }

    @Bean
    public MessageConverter jacksonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
