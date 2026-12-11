package com.Joaquim_Manjama.Khalendara.Utils;

import com.Joaquim_Manjama.Khalendara.DTO.EventRequestDTO;
import com.Joaquim_Manjama.Khalendara.Exception.EventException;
import com.Joaquim_Manjama.Khalendara.Model.CalImport;
import com.Joaquim_Manjama.Khalendara.Model.Event;
import com.Joaquim_Manjama.Khalendara.Service.EventService;
import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.property.DateProperty;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.io.StringReader;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ICalendarParser {
    private static final int MAX_EVENT_TEXT_LENGTH = 500;

    public static List<Event> parseCalendar(String content, CalImport calImport) throws EventException {

        List<Event> list = new ArrayList<>();

        try {
            Calendar calendar = new CalendarBuilder()
                    .build(new StringReader(content));

            for (VEvent event: calendar.<VEvent>getComponents("VEVENT")) {
                EventRequestDTO eventDTO = extractEvent(event, calImport.getEventCategory().toString());
                Event ev = EventService.convertToEvent(eventDTO);
                ev.setCalImport(calImport);
                ev.setUser(calImport.getUser());
                list.add(ev);
            }
        } catch (IOException | ParserException | DateTimeException e) {
            throw new EventException(HttpStatus.BAD_REQUEST, "Could not read the calendar's iCalendar data.");
        }

        return list;

    }

    private static EventRequestDTO extractEvent(VEvent event, String category) {
        // Your feed has one category per CATEGORIES property.
        String title = fitEventText(event.<Property>getProperties("CATEGORIES")
                .stream()
                .map(Property::getValue)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .max(Comparator.comparingInt(String::length))
                .orElseGet(() -> propertyValue(event, "SUMMARY")));

        String description = fitEventText(propertyValue(event, "DESCRIPTION"));
        String location = fitEventText(propertyValue(event, "LOCATION"));

        Temporal startValue = event.<DateProperty<?>>getProperty("DTSTART").map(DateProperty::getDate)
                .orElseThrow(() -> new EventException(HttpStatus.BAD_REQUEST, "A calendar event is missing its start date."));
        Temporal endValue = event.<Temporal>getEndDate().map(DateProperty::getDate)
                .orElseThrow(() -> new EventException(HttpStatus.BAD_REQUEST, "A calendar event is missing its end date."));

        if (startValue instanceof LocalDate date) {
            if (!date.plusDays(1).equals(endValue)) {
                throw new EventException(HttpStatus.BAD_REQUEST, "All-day calendar events must cover a single day.");
            }
            return new EventRequestDTO(title, description, location, date.toString(), null, null, true, category);
        }

        LocalDateTime start = eventDateTime(startValue);
        LocalDateTime end = eventDateTime(endValue);
        if (!start.toLocalDate().equals(end.toLocalDate())) {
            throw new EventException(HttpStatus.BAD_REQUEST, "Overnight calendar events are not supported.");
        }

        DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm");

        return new EventRequestDTO(
                title,
                description,
                location,
                start.toLocalDate().toString(),
                start.toLocalTime().format(timeFormat),
                end.toLocalTime().format(timeFormat),
                false,
                category
        );
    }

    private static String propertyValue(VEvent event, String name) {
        return event.<Property>getProperty(name)
                .map(Property::getValue)
                .orElse("");
    }

    private static String fitEventText(String value) {
        String text = value.replace("\n", "");
        if (text.length() <= MAX_EVENT_TEXT_LENGTH) return text;

        int end = MAX_EVENT_TEXT_LENGTH;
        if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return text.substring(0, end);
    }

    private static LocalDateTime eventDateTime(Temporal value) {
        // Convert timestamps representing an instant into London time.
        if (value.isSupported(java.time.temporal.ChronoField.INSTANT_SECONDS)) {
            return Instant.from(value)
                    .atZone(ZoneId.of("Europe/London"))
                    .toLocalDateTime();
        }

        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime;
        }

        throw new EventException(HttpStatus.BAD_REQUEST, "A calendar event has an unsupported date or time.");
    }
}
