package com.Joaquim_Manjama.Khalendara.Service;

import com.Joaquim_Manjama.Khalendara.DTO.EventDTO;
import com.Joaquim_Manjama.Khalendara.DTO.EventRequestDTO;
import com.Joaquim_Manjama.Khalendara.DTO.UserDTO;
import com.Joaquim_Manjama.Khalendara.Enums.EventCategory;
import com.Joaquim_Manjama.Khalendara.Exception.AuthException;
import com.Joaquim_Manjama.Khalendara.Exception.EventException;
import com.Joaquim_Manjama.Khalendara.Model.Event;
import com.Joaquim_Manjama.Khalendara.Model.User;
import com.Joaquim_Manjama.Khalendara.Repository.EventRepository;
import com.Joaquim_Manjama.Khalendara.Repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@Service
public class EventService {

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Transactional
    public EventDTO updateEvent(UserDTO userDTO, String id, EventRequestDTO eventRequestDTO) {
        User user = getUser(userDTO);
        Optional<Event> optionalEvent = eventRepository.findByIdAndUserId(id, user.getId());

        if (optionalEvent.isPresent()) {
            Event oldEvent = optionalEvent.get();
            Event newEvent = convertToEvent(eventRequestDTO);
            newEvent.setId(oldEvent.getId());
            newEvent.setUser(oldEvent.getUser());

            eventRepository.save(newEvent);

            return convertToDTO(newEvent);
        }

        throw EventException.EventNotFound();
    }

    @Transactional
    public EventDTO deleteEvent(UserDTO userDTO, String id) {
        User user = getUser(userDTO);
        Optional<Event> optionalEvent = eventRepository.findByIdAndUserId(id, user.getId());

        if (optionalEvent.isPresent()) {
            Event event = optionalEvent.get();

            user.getEvents().remove(event);
            eventRepository.delete(event);

            return convertToDTO(event);
        }

        throw EventException.EventNotFound();
    }

    public List<EventDTO> getAll(UserDTO userDTO) {
        User user = getUser(userDTO);
        return eventRepository.findByUserId(user.getId()).stream().map(this::convertToDTO).toList();
    }

    @Transactional
    public EventDTO createEvent(UserDTO userDTO, EventRequestDTO eventRequestDTO) {

        User user = getUser(userDTO);
        Event event = convertToEvent(eventRequestDTO);

        // OVERLAPPING EVENTS -> not sure whether to prevent them

//        List<Event> optionalEvents = eventRepository.findByUserIdAndDate(user.getId(), event.getDate());
//
//
//        if (!optionalEvents.isEmpty()) {
//            for (Event existingEvent:  optionalEvents) {
//                if (existingEvent.getStartTime().equals(event.getStartTime()) && existingEvent.getEndTime().equals(event.getEndTime()))
//                    return null; // Return an exception or handle overlapping events in UI
//            }
//        }

        event.setUser(user);
        user.getEvents().add(event);

        return convertToDTO(eventRepository.save(event));
    }

    private User getUser(UserDTO userDTO) {
        Optional<User> optionalUser = userRepository.findById(userDTO.id());

        if (optionalUser.isEmpty()) throw AuthException.UserNotFound();
        return optionalUser.get();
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

    private int[] getDateAndTime(EventRequestDTO eventRequestDTO) {
        int[] dateAndTime = new int[7];
        try {
            int year = Integer.parseInt(eventRequestDTO.date().split("-")[0]);
            int month = Integer.parseInt(eventRequestDTO.date().split("-")[1]);
            int day = Integer.parseInt(eventRequestDTO.date().split("-")[2]);

            if (eventRequestDTO.title() == null || eventRequestDTO.title().isBlank())
                throw EventException.MissingTitle();

            if (eventRequestDTO.title().length() > 500
                    || eventRequestDTO.description() == null || eventRequestDTO.description().length() > 500
                    || eventRequestDTO.location() == null || eventRequestDTO.location().length() > 500)
                throw EventException.DataTooLarge();

            LocalDate.of(year, month, day);
            dateAndTime[0] = year;
            dateAndTime[1] = month;
            dateAndTime[2] = day;
            if (!eventRequestDTO.allDay()) {
                String[] startTime = eventRequestDTO.startTime().split(":");
                int startHour = Integer.parseInt(startTime[0]);
                int startMinute = Integer.parseInt(startTime[1]);

                String[] endTime = eventRequestDTO.endTime().split(":");
                int endHour = Integer.parseInt(endTime[0]);
                int endMinute = Integer.parseInt(endTime[1]);

                if (!LocalTime.of(endHour, endMinute).isAfter(LocalTime.of(startHour, startMinute)))
                    throw EventException.TimeNotRight();
                dateAndTime[3] = startHour;
                dateAndTime[4] = startMinute;
                dateAndTime[5] = endHour;
                dateAndTime[6] = endMinute;
            }
            EventCategory.valueOf(eventRequestDTO.eventCategory());

        } catch (EventException e) {
            throw e;
        } catch (IllegalArgumentException | java.time.DateTimeException | IndexOutOfBoundsException | NullPointerException e) {
            throw EventException.IncorectDateOrTimeFormat();
        }

        return dateAndTime;
    }

    private Event convertToEvent(EventRequestDTO eventRequestDTO) {
        int[] dateAndTime = getDateAndTime(eventRequestDTO);
        int year = dateAndTime[0];
        int month = dateAndTime[1];
        int day = dateAndTime[2];
        int startHour = dateAndTime[3];
        int startMinute = dateAndTime[4];
        int endHour = dateAndTime[5];
        int endMinute = dateAndTime[6];

        Event event = new Event();
        event.setTitle(eventRequestDTO.title());
        event.setDescription(eventRequestDTO.description());
        event.setLocation(eventRequestDTO.location());
        event.setDate(LocalDate.of(year, month, day));
        event.setAllDay(eventRequestDTO.allDay());
        event.setStartTime(eventRequestDTO.allDay() ? null : LocalTime.of(startHour, startMinute));
        event.setEndTime(eventRequestDTO.allDay() ? null : LocalTime.of(endHour, endMinute));
        event.setEventCategory(EventCategory.valueOf(eventRequestDTO.eventCategory()));

        return event;
    }
}
