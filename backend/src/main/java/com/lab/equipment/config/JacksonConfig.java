package com.lab.equipment.config;

import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;

/**
 * Jackson 全局日期格式配置
 * <p>
 * 序列化：统一输出 "yyyy-MM-dd HH:mm"（不带秒）
 * 反序列化：同时接受 "yyyy-MM-dd HH:mm" 和 "yyyy-MM-dd HH:mm:ss"
 */
@Configuration
public class JacksonConfig {

    /** 序列化：固定不带秒 */
    private static final DateTimeFormatter SER_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 反序列化：同时接受带秒和不带秒 */
    private static final DateTimeFormatter FLEXIBLE_DATETIME = new DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd HH:mm")
            .optionalStart()
            .appendLiteral(':')
            .appendValue(ChronoField.SECOND_OF_MINUTE, 2)
            .optionalEnd()
            .toFormatter();

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jsonCustomizer() {
        LocalDateTimeDeserializer flexibleDeser = new LocalDateTimeDeserializer(FLEXIBLE_DATETIME);
        return builder -> {
            builder.serializers(new LocalDateTimeSerializer(SER_FORMAT), new LocalDateSerializer(DATE_FORMAT));
            builder.deserializers(flexibleDeser, new LocalDateDeserializer(DATE_FORMAT));
        };
    }
}
