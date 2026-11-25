package com.Joaquim_Manjama.Khalendara.Controller;

import com.Joaquim_Manjama.Khalendara.DTO.CalImportDTO;
import com.Joaquim_Manjama.Khalendara.DTO.ICSImport;
import com.Joaquim_Manjama.Khalendara.DTO.UserDTO;
import com.Joaquim_Manjama.Khalendara.Model.CalImport;
import com.Joaquim_Manjama.Khalendara.Service.CalImportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/imports")
public class CalImportController {

    @Autowired
    private CalImportService calImportService;

    @PostMapping("/ics")
    public ResponseEntity<?> importCalImport(@RequestBody ICSImport icsImport, @AuthenticationPrincipal UserDTO userDTO) {
        CalImportDTO calImport = calImportService.addCalImportById(icsImport, userDTO);
        return new ResponseEntity<>(calImport, HttpStatus.OK);
    }

}
