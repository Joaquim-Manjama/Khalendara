package com.Joaquim_Manjama.Khalendara.Service;

import com.Joaquim_Manjama.Khalendara.DTO.EventDTO;
import com.Joaquim_Manjama.Khalendara.DTO.EventRequestDTO;
import com.Joaquim_Manjama.Khalendara.DTO.ICalendarImportDTO;
import com.Joaquim_Manjama.Khalendara.DTO.UserDTO;
import com.Joaquim_Manjama.Khalendara.Exception.EventException;
import com.Joaquim_Manjama.Khalendara.Exception.ImportException;
import com.Joaquim_Manjama.Khalendara.Utils.ICalendarParser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class ICalendarImportService {

    @Autowired
    EventService eventService;

    @Transactional
    public List<EventDTO> importEvents(UserDTO userDTO, ICalendarImportDTO calendarImportDTO) {
        List<EventDTO> events = new ArrayList<>();

        String content = fetchCalendarData(calendarImportDTO.url());
        List<EventRequestDTO> calendar = ICalendarParser.parseCalendar(content, calendarImportDTO.category());

        for (EventRequestDTO event : calendar) {

            LocalDate eventDate = LocalDate.parse(event.date());

            if (!eventDate.isBefore(LocalDate.now())) {
                events.add(eventService.createEvent(userDTO, event));
            }
        }

        return events;
    }

    private static String fetchCalendarData(String url) {

        try (HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build()) {

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(validateUrl(url))
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );

            if (response.statusCode() != 200 && response.statusCode() != 301 && response.statusCode() != 302) {
                throw EventException.EventFetchFailed();
            }

            String content = response.body();
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

            int maxBytes = 1_000_000;

            if (bytes.length > maxBytes) throw ImportException.FileTooLarge();

            return content;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw EventException.EventImportFailed();
        } catch (IOException e) {
            throw EventException.EventFetchFailed();
        }
    }

    private static URI validateUrl(String url) {
        URI uri = URI.create(url);
        String scheme = uri.getScheme();

        boolean https = "https".equalsIgnoreCase(scheme);
        boolean http = "http".equalsIgnoreCase(scheme);

        if ((!http && !https)
                || uri.getHost() == null
                || uri.getRawUserInfo() != null
                || uri.getRawFragment() != null
                || uri.getRawQuery() != null
                || uri.getRawPath() == null
                || !uri.getRawPath().endsWith(".ics")) {
            throw ImportException.InvalidUrl();
        }

        int allowedPort = https ? 443 : 80;

        if (uri.getPort() != -1 && uri.getPort() != allowedPort) {
            throw ImportException.PortNotAllowed();
        }

        return uri;
    }
}
