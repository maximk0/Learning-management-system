package edu.lms.common.api;

import java.net.URI;
import org.springframework.http.ResponseEntity;

public final class Responses {
    private Responses() {}

    public static <T> ResponseEntity<T> created(String path, T body) {
        return ResponseEntity.created(URI.create("/api" + path)).body(body);
    }
}
