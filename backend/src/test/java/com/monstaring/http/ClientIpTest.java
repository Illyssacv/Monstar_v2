package com.monstaring.http;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpTest {

    private static final Set<String> TRUSTED = Set.of("127.0.0.1", "10.0.0.5");

    private static String resolve(String remote, String... forwarded) {
        return ClientIp.resolve(remote, Collections.enumeration(List.of(forwarded)), TRUSTED);
    }

    @Test
    void ignoresHeaderFromUntrustedSender() {
        assertEquals("203.0.113.9", resolve("203.0.113.9", "1.1.1.1"));
    }

    @Test
    void readsRealIpBehindProxies() {
        assertEquals("127.0.0.1", resolve("127.0.0.1"));
        assertEquals("203.0.113.9", resolve("127.0.0.1", "203.0.113.9"));
        assertEquals("203.0.113.9", resolve("127.0.0.1", "203.0.113.9, 10.0.0.5"));
        assertEquals("203.0.113.9", resolve("127.0.0.1", "::ffff:203.0.113.9"));
    }

    @Test
    void spoofedPartOfHeaderIsNotUsed() {
        assertEquals("203.0.113.9", resolve("127.0.0.1", "8.8.8.8, 203.0.113.9"));
        assertEquals("203.0.113.9", resolve("127.0.0.1", "8.8.8.8", "203.0.113.9"));
        assertEquals("127.0.0.1", resolve("127.0.0.1", "evil.example.com"));
        assertEquals("127.0.0.1", resolve("127.0.0.1", ""));
    }

    @Test
    void groupsIpv6BySubnet() {
        assertEquals(resolve("2001:db8:1:2::1"), resolve("2001:db8:1:2:ffff::9"));
        assertEquals("2001:db8:1:3::/64", resolve("2001:db8:1:3::1"));
    }
}
