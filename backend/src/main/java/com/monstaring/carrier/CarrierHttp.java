package com.monstaring.carrier;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/** HTTP client gọi ra hãng vận chuyển, có giới hạn thời gian để một hãng chậm không giữ mãi tác vụ nền. */
final class CarrierHttp {

    private CarrierHttp() {}

    static RestClient.Builder client(String baseUrl) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(factory).baseUrl(baseUrl.replaceAll("/+$", ""))
                .defaultHeader("Accept", "application/json");
    }
}
