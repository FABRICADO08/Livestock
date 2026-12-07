package com.livestock;

import java.util.LinkedHashMap;
import java.util.Map;

/** Shared response-body factory for successful API operations. */
final class ApiResponseSupport {

    private ApiResponseSupport() {
    }

    static Map<String, Object> success(String message, int statusCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "success");
        body.put("message", message);
        body.put("code", statusCode);
        return body;
    }
}
