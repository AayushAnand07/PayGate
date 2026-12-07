package org.gateway.paygate.common.config;

import lombok.Getter;
import lombok.Setter;
import org.gateway.paygate.common.enums.EventAggregateType;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.util.Map;


@ConfigurationProperties(prefix="app.kafka")
public record KafkaProperties(
        Map<String,String> topics
) {

    public String topicFor(EventAggregateType aggregateType){
        System.out.println("Kafka topics bound: " + topics);
        String topic =   topics.get(aggregateType.name().toLowerCase());
        if(topic == null) {
            throw new IllegalArgumentException("No topic configured for aggregate type: " + aggregateType);
        }
        return topic;

    }
}
