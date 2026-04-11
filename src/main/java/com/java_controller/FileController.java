package com.java_controller;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@RestController
@RequestMapping("/archivos")
public class FileController {

    // Ruta de archivos en Ubuntu Server
    private final Path PATH = Paths.get("/mnt/hdd/archivos");

    // Subir archivos
    @PostMapping("/upload")
    public String upload(@RequestParam("file") MultipartFile file) throws IOException {
        Path path = Paths.get(PATH + file.getOriginalFilename());
        Files.write(path, file.getBytes());
        return "OK";
    }

    // Listar archivos
    @GetMapping
    public List<String> list() throws IOException {
        return Files.list(Paths.get(PATH.toUri()))
                .map(p -> p.getFileName().toString())
                .toList();
    }

    // Ver archivo (streaming automático)
    @GetMapping("/{filename}")
    public ResponseEntity<Resource> getFile(@PathVariable String filename) throws IOException {
        Path path = Paths.get(PATH + filename);
        Resource resource = new UrlResource(path.toUri());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(resource);
    }
}
