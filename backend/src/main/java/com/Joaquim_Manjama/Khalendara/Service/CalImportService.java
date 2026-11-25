package com.Joaquim_Manjama.Khalendara.Service;

import com.Joaquim_Manjama.Khalendara.DTO.CalImportDTO;
import com.Joaquim_Manjama.Khalendara.DTO.ICSImport;
import com.Joaquim_Manjama.Khalendara.DTO.UserDTO;
import com.Joaquim_Manjama.Khalendara.Exception.AuthException;
import com.Joaquim_Manjama.Khalendara.Model.CalImport;
import com.Joaquim_Manjama.Khalendara.Model.User;
import com.Joaquim_Manjama.Khalendara.Repository.CalImportRepository;
import com.Joaquim_Manjama.Khalendara.Repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class CalImportService {

    @Autowired
    private CalImportRepository calImportRepository;

    @Autowired
    private UserRepository userRepository;

    public CalImportDTO addCalImportById(ICSImport icsImport, UserDTO userDTO) {
        User user = getUser(userDTO);
        CalImport calImport =  new CalImport();
        calImport.setUrl(icsImport.url());
        calImport.setTitle(icsImport.title());
        calImport.setUser(user);
        return convertToDTO(calImportRepository.save(calImport));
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
                calImport.getTitle()
        );
    }
}
