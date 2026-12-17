package kg.tickets.controller;

import jakarta.servlet.http.HttpServletRequest;
import kg.tickets.dto.MessageResponse;
import kg.tickets.dto.TicketFile;
import kg.tickets.service.AuthService;
import kg.tickets.service.FileService;
import org.springframework.http.ResponseEntity;
import java.io.IOException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/listings/{id}/file")
public class FileController {
    private final FileService files;
    private final AuthService auth;

    public FileController(FileService files, AuthService auth) {
        this.files = files;
        this.auth = auth;
    }

    /** Тело запроса это сам файл (PDF, PNG или JPG). */
    @PostMapping
    public MessageResponse upload(@RequestHeader(value = "Authorization", required = false) String header, @PathVariable long id, HttpServletRequest request) throws IOException {
        files.upload(auth.requireUser(header), id, request.getInputStream());
        return new MessageResponse("Файл загружен, объявление опубликовано");
    }

    @GetMapping
    public ResponseEntity<byte[]> download(@RequestHeader(value = "Authorization", required = false) String header, @PathVariable long id) throws IOException {
        TicketFile file = files.download(auth.requireUser(header), id);
        return ResponseEntity.ok()
                .header("Content-Type", file.contentType())
                .header("Content-Disposition", "attachment; filename=\"" + file.downloadName() + "\"")
                .body(file.data());
    }
}
