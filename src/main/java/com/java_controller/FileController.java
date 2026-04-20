package com.java_controller;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/archivos")
public class FileController {

    // 1. FORZAMOS la barra al final del String
    private final String RUTA_BASE = "/mnt/hdd/archivos/";

    @PostMapping("/upload")
    public String upload(@RequestParam("file") MultipartFile file) {
        try {
            String nombreLimpio = file.getOriginalFilename();

            // 2. CREACIÓN MANUAL DE LA CARPETA
            java.io.File carpeta = new java.io.File(RUTA_BASE);
            if (!carpeta.exists()) {
                boolean creada = carpeta.mkdirs();
                System.out.println("¿Carpeta creada ahora?: " + creada);
            }

            // 3. CONCATENACIÓN MANUAL PURA (Sin confiar en constructores automáticos)
            String rutaFinal = RUTA_BASE + nombreLimpio;
            java.io.File destino = new java.io.File(rutaFinal);

            System.out.println("🚀 RUTA ABSOLUTA DESTINO: " + destino.getAbsolutePath());

            // 4. USAR EL MÉTODO TRADICIONAL DE COPIA (A veces transferTo da problemas en discos montados)
            java.nio.file.Files.copy(
                    file.getInputStream(),
                    destino.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
            );

            return "OK";
        } catch (Exception e) {
            e.printStackTrace();
            return "Error: " + e.getMessage();
        }
    }

    @GetMapping
    public List<String> list() {
        java.io.File carpeta = new java.io.File(RUTA_BASE);
        String[] lista = carpeta.list();
        return lista != null ? java.util.Arrays.asList(lista) : java.util.List.of();
    }

    @GetMapping("/{filename}")
    public ResponseEntity<Resource> getFile(@PathVariable String filename) throws IOException {
        // Concatenación manual aquí también
        java.io.File archivo = new java.io.File(RUTA_BASE + filename);

        if (!archivo.exists()) {
            return ResponseEntity.notFound().build();
        }

        Resource resource = new UrlResource(archivo.toURI());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(resource);
    }
}
