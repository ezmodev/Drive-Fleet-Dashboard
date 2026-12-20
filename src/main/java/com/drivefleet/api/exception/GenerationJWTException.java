package com.drivefleet.api.exception;

import io.jsonwebtoken.JwtException;

public class GenerationJWTException extends RuntimeException {
    public GenerationJWTException(String message, JwtException ex) {super(message, ex);}
}
