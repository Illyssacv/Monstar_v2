package com.monstaring.http;

/** Một endpoint. Giống một method trong @RestController của Spring. */
@FunctionalInterface
public interface Handler {
    void handle(Ctx ctx) throws Exception;
}
