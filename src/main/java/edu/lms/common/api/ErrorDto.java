package edu.lms.common.api;

import java.time.Instant;
import java.util.Map;

public record ErrorDto(String code, String message, Map<String, String> fieldErrors,
                       Instant timestamp, String requestId) {}
