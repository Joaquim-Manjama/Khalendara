package com.Joaquim_Manjama.Khalendara.Exception;

import org.springframework.http.HttpStatus;

public class ImportException extends RuntimeException {

    private HttpStatus status;

    public ImportException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {return this.status;}

    public static ImportException InvalidUrl() {
        return new ImportException(HttpStatus.BAD_REQUEST, "Invalid URL");
    }

    public static ImportException PortNotAllowed() {
        return new ImportException(HttpStatus.METHOD_NOT_ALLOWED, "Port not allowed");
    }
}
