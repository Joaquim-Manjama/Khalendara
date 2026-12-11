package com.Joaquim_Manjama.Khalendara.Exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class ImportException extends RuntimeException {

    private final HttpStatus status;

    public ImportException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static ImportException InvalidUrl() {
        return new ImportException(HttpStatus.BAD_REQUEST, "Invalid URL");
    }

    public static ImportException ICSCalendarNotFound() {
        return new ImportException(HttpStatus.NOT_FOUND, "ICS Calendar Not Found");
    }

    public static ImportException FileTooLarge() {
        return new ImportException(HttpStatus.CONTENT_TOO_LARGE, "File must be 1 MB or less");
    }

    public static ImportException PortNotAllowed() {
        return new ImportException(HttpStatus.METHOD_NOT_ALLOWED, "Port not allowed");
    }

    public static ImportException NotYourCalendar() {
        return new ImportException(HttpStatus.FORBIDDEN, "You are not the owner of this calendar");
    }
}
