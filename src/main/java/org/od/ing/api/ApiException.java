package org.od.ing.api;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public ApiException(String code, HttpStatus status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public static ApiException badToken(String message) {
        return new ApiException("bad_token", HttpStatus.UNAUTHORIZED, message);
    }

    public static ApiException invalidInput(String message) {
        return new ApiException("invalid_input", HttpStatus.BAD_REQUEST, message);
    }

    public static ApiException notFound(String code, String message) {
        return new ApiException(code, HttpStatus.NOT_FOUND, message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException("forbidden", HttpStatus.FORBIDDEN, message);
    }

    public static ApiException conflict(String code, HttpStatus status, String message) {
        return new ApiException(code, status, message);
    }
}