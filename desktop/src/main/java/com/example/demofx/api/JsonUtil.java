package com.example.demofx.api;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/** Một ObjectMapper dùng chung cho toàn app (thread-safe). */
public final class JsonUtil {

    public static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())                       // LocalDate, OffsetDateTime...
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)    // ngày dạng "2026-12-07"
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES); // React gửi thừa field không lỗi

    private JsonUtil() {}
}
