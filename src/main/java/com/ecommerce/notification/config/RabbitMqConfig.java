package com.ecommerce.notification.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqConfig {

    public static final String EVENTS_EXCHANGE = "ecommerce.events.exchange";
    public static final String DLX_EXCHANGE = "ecommerce.dlx.exchange";

    public static final String ORDER_EMAIL_QUEUE = "ecommerce.email.order.queue";
    public static final String KYC_EMAIL_QUEUE = "ecommerce.email.kyc.queue";
    public static final String STOCK_EMAIL_QUEUE = "ecommerce.email.stock.queue";
    public static final String EMAIL_DLQ = "ecommerce.email.dlq";

    public static final String ORDER_ROUTING_PATTERN = "email.order.*";
    public static final String KYC_ROUTING_PATTERN = "email.kyc.*";
    public static final String STOCK_ROUTING_PATTERN = "email.stock.*";

    public static final String RK_ORDER_CONFIRMED = "email.order.confirmed";
    public static final String RK_ORDER_STATUS = "email.order.status";
    public static final String RK_KYC_DECISION = "email.kyc.decision";
    public static final String RK_LOW_STOCK = "email.stock.low";
    public static final String RK_DLQ = "email.dlq";

    @Bean
    public TopicExchange ecommerceEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX_EXCHANGE, true, false);
    }

    @Bean
    public Queue orderEmailQueue() {
        return QueueBuilder.durable(ORDER_EMAIL_QUEUE)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(RK_DLQ)
                .build();
    }

    @Bean
    public Queue kycEmailQueue() {
        return QueueBuilder.durable(KYC_EMAIL_QUEUE)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(RK_DLQ)
                .build();
    }

    @Bean
    public Queue stockEmailQueue() {
        return QueueBuilder.durable(STOCK_EMAIL_QUEUE)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(RK_DLQ)
                .build();
    }

    @Bean
    public Queue emailDeadLetterQueue() {
        return QueueBuilder.durable(EMAIL_DLQ).build();
    }

    @Bean
    public Binding orderEmailBinding(Queue orderEmailQueue, TopicExchange ecommerceEventsExchange) {
        return BindingBuilder.bind(orderEmailQueue).to(ecommerceEventsExchange).with(ORDER_ROUTING_PATTERN);
    }

    @Bean
    public Binding kycEmailBinding(Queue kycEmailQueue, TopicExchange ecommerceEventsExchange) {
        return BindingBuilder.bind(kycEmailQueue).to(ecommerceEventsExchange).with(KYC_ROUTING_PATTERN);
    }

    @Bean
    public Binding stockEmailBinding(Queue stockEmailQueue, TopicExchange ecommerceEventsExchange) {
        return BindingBuilder.bind(stockEmailQueue).to(ecommerceEventsExchange).with(STOCK_ROUTING_PATTERN);
    }

    @Bean
    public Binding dlqBinding(Queue emailDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(emailDeadLetterQueue).to(deadLetterExchange).with(RK_DLQ);
    }

    @Bean
    public MessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        RabbitAdmin admin = new RabbitAdmin(connectionFactory);
        admin.setIgnoreDeclarationExceptions(true);
        return admin;
    }
}
