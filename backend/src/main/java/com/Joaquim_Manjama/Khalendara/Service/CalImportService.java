package com.Joaquim_Manjama.Khalendara.Service;

import com.Joaquim_Manjama.Khalendara.DTO.CalImportDTO;
import com.Joaquim_Manjama.Khalendara.DTO.CalImportRequestDTO;
import com.Joaquim_Manjama.Khalendara.DTO.EventDTO;
import com.Joaquim_Manjama.Khalendara.DTO.UserDTO;
import com.Joaquim_Manjama.Khalendara.Enums.EventCategory;
import com.Joaquim_Manjama.Khalendara.Exception.AuthException;
import com.Joaquim_Manjama.Khalendara.Model.CalImport;
import com.Joaquim_Manjama.Khalendara.Model.User;
import com.Joaquim_Manjama.Khalendara.Repository.CalImportRepository;
import com.Joaquim_Manjama.Khalendara.Repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class CalImportService {

    @Autowired
    private CalImportRepository calImportRepository;

    @Autowired
    private UserRepository userRepository;

    public CalImportDTO addCalImportById(CalImportRequestDTO calImportRequestDTO, UserDTO userDTO) {
        User user = getUser(userDTO);
        CalImport calImport = convertToEntity(calImportRequestDTO);
        calImport.setUser(user);
        return convertToDTO(calImportRepository.save(calImport));
    }

    public List<EventDTO> importEvents(String id) {

        return new ArrayList<>();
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
}
