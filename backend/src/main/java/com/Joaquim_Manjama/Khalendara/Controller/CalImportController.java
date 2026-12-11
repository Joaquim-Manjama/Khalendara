package com.Joaquim_Manjama.Khalendara.Controller;

import com.Joaquim_Manjama.Khalendara.DTO.CalImportDTO;
import com.Joaquim_Manjama.Khalendara.DTO.CalImportRequestDTO;
import com.Joaquim_Manjama.Khalendara.DTO.EventDTO;
import com.Joaquim_Manjama.Khalendara.DTO.UserDTO;
import com.Joaquim_Manjama.Khalendara.Service.CalImportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/imports")
public class CalImportController {

    @Autowired
    private CalImportService calImportService;

    @PostMapping("/ics")
    public ResponseEntity<?> importCalImport(@RequestBody CalImportRequestDTO calImportRequestDTO, @AuthenticationPrincipal UserDTO userDTO) {
        CalImportDTO calImport = calImportService.addCalImportById(calImportRequestDTO, userDTO);
        return new ResponseEntity<>(calImport, HttpStatus.OK);
    }

    @PostMapping("/ics/events/{id}")
    public ResponseEntity<?> importEvents(@PathVariable String id, @AuthenticationPrincipal UserDTO userDTO) {
        List<EventDTO> events = calImportService.importEvents(id, userDTO);
        return new ResponseEntity<>(events, HttpStatus.OK);
    }

}
