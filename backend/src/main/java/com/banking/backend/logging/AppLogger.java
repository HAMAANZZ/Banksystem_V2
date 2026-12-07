package com.banking.backend.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AppLogger {

    private static final Logger LOGGER = LoggerFactory.getLogger(AppLogger.class);

    private AppLogger() {
    }

    public static void warn(String message) {
        LOGGER.warn(message);
    }

    public static void error(String message) {
        LOGGER.error(message);
    }

    public static void error(String message, Throwable cause) {
        LOGGER.error(message, cause);
    }
}
