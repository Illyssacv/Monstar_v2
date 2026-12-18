package com.monstaring.application.port;

import java.util.function.Supplier;

/** Chạy nhiều thao tác repository trong một transaction: thành công thì commit, có exception thì rollback. */
public interface TransactionManager {
    <T> T inTransaction(Supplier<T> work);
}
