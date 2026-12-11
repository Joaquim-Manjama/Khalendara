package com.Joaquim_Manjama.Khalendara.Service;

import com.Joaquim_Manjama.Khalendara.DTO.*;
import com.Joaquim_Manjama.Khalendara.Enums.EventCategory;
import com.Joaquim_Manjama.Khalendara.Exception.AuthException;
import com.Joaquim_Manjama.Khalendara.Exception.ImportException;
import com.Joaquim_Manjama.Khalendara.Model.CalImport;
import com.Joaquim_Manjama.Khalendara.Model.Event;
import com.Joaquim_Manjama.Khalendara.Model.User;
import com.Joaquim_Manjama.Khalendara.Repository.CalImportRepository;
import com.Joaquim_Manjama.Khalendara.Repository.EventRepository;
import com.Joaquim_Manjama.Khalendara.Repository.UserRepository;
import com.Joaquim_Manjama.Khalendara.Utils.ICalendarParser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class CalImportService {

    @Autowired
    private CalImportRepository calImportRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ICalendarImportService ICSCalendarImportService;

    @Autowired
    private EventRepository eventRepository;

    @Transactional
    public CalImportDTO addCalImportById(CalImportRequestDTO calImportRequestDTO, UserDTO userDTO) {
        User user = getUser(userDTO);
        CalImport calImport = convertToEntity(calImportRequestDTO);
        calImport.setUser(user);
        CalImport calendar = calImportRepository.save(calImport);
        importEvents(calendar.getId(), userDTO);
        return convertToDTO(calendar);
    }

    @Transactional
    public List<EventDTO> importEvents(String id, UserDTO userDTO) {
        Optional<CalImport> possibleCalendar = calImportRepository.findById(id);

        if (possibleCalendar.isPresent()) {
            CalImport calImport = possibleCalendar.get();

            String userId = calImport.getUser().getId();

            if (!userId.equals(userDTO.id())) throw ImportException.NotYourCalendar();

            String content = ICSCalendarImportService.fetchCalendarData(calImport.getUrl());
            List<Event> events = ICalendarParser.parseCalendar(content, calImport);
            eventRepository.deleteAllByCalImportId(calImport.getId());
            eventRepository.saveAll(events);

            return events.stream().map(this::convertToDTO).toList();
        }

        throw ImportException.ICSCalendarNotFound();
    }

    private User getUser(UserDTO userDTO) {
        Optional<User> optionalUser = userRepository.findById(userDTO.id());

        if (optionalUser.isEmpty()) throw AuthException.UserNotFound();

        return optionalUser.get();
    }

    private CalImportDTO convertToDTO(CalImport calImport) {
        return new CalImportDTO(
                calImport.getId(),
                calImport.getUrl(),
                calImport.getTitle(),
                calImport.getEventCategory().toString()
        );
    }

    private CalImport convertToEntity(CalImportRequestDTO calImportRequestDTO) {
        CalImport calImport = new CalImport();
        calImport.setUrl(calImportRequestDTO.url());
        calImport.setTitle(calImportRequestDTO.title());
        calImport.setEventCategory(EventCategory.valueOf(calImportRequestDTO.eventCategory()));
        return calImport;
    }

    private EventDTO convertToDTO(Event event) {
        return new EventDTO(
                event.getId(),
                event.getTitle(),
                event.getDescription(),
                event.getLocation(),
                event.getDate().toString(),
                event.getStartTime() == null ? null : event.getStartTime().toString(),
                event.getEndTime() == null ? null : event.getEndTime().toString(),
                event.getAllDay(),
                event.getEventCategory().toString()
        );
    }
}
