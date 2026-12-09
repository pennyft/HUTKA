package com.hutka.backend.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.type.LogicalType;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

@Configuration(proxyBeanMethods = false)
public class JsonRequestConfiguration implements WebMvcConfigurer {

    private static final Pattern DATE_PREFIX = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}.*");

    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        for (HttpMessageConverter<?> converter : converters) {
            if (converter instanceof MappingJackson2HttpMessageConverter jackson) {
                jackson.setObjectMapper(strictMapper(jackson.getObjectMapper()));
            }
        }
    }

    static ObjectMapper strictMapper(ObjectMapper source) {
        SimpleModule types = new SimpleModule();
        types.addDeserializer(String.class, new TextValueDeserializer<>(String.class, Function.identity()));
        types.addDeserializer(Instant.class, new TextValueDeserializer<>(Instant.class, Instant::parse));
        types.addDeserializer(LocalDate.class, new TextValueDeserializer<>(LocalDate.class, LocalDate::parse));

        ObjectMapper mapper = source.copy()
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .registerModule(types);
        for (LogicalType type : List.of(LogicalType.Integer, LogicalType.Float, LogicalType.Boolean)) {
            mapper.coercionConfigFor(type)
                    .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail);
        }
        return mapper;
    }

    private static final class TextValueDeserializer<T> extends StdScalarDeserializer<T> {

        private final Class<T> type;
        private final Function<String, T> parse;

        private TextValueDeserializer(Class<T> type, Function<String, T> parse) {
            super(type);
            this.type = type;
            this.parse = parse;
        }

        @Override
        public T deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(type, "Expected a JSON string");
            }
            String value = parser.getText();
            if (value.indexOf('\0') >= 0) {
                return context.reportInputMismatch(type, "Unexpected null character");
            }
            if (type != String.class && !DATE_PREFIX.matcher(value).matches()) {
                return context.reportInputMismatch(type, "Expected a date with a four-digit year");
            }
            try {
                return parse.apply(value);
            } catch (DateTimeParseException e) {
                return context.reportInputMismatch(type, "Invalid ISO date");
            }
        }
    }
}
