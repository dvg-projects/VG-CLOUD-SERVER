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
            String nombreLimpio = System.currentTimeMillis() + "_" + file.getOriginalFilename();

            // 2. CREACIÓN MANUAL DE LA CARPETA
            java.io.File carpeta = new java.io.File(RUTA_BASE);
            if (!carpeta.exists()) {
                boolean creada = carpeta.mkdirs();
                System.out.println("¿Carpeta creada ahora?: " + creada);
            }

            // 3. CONCATENACIÓN MANUAL PURA (Sin confiar en constructores automáticos)
            String rutaFinal = RUTA_BASE + nombreLimpio;
            java.io.File destino = new java.io.File(rutaFinal);

            System.out.println("RUTA ABSOLUTA DESTINO: " + destino.getAbsolutePath());

            // 4. Copiamos el archivo.
            java.nio.file.Files.copy(
                    file.getInputStream(),
                    destino.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
            );

            // 4.1. CONVERSIÓN de archivos .heic o .heif de imágenes en iOS al estándar .jpg mediante
            // ffmpeg (instalado en el servidor Ubuntu). Así al pillar un archivo desde un Android, no da ningún "jari".

            String lower = nombreLimpio.toLowerCase();

            // Ubicación de ffmpeg para que SpringBoot no se pierda, que es un cachondete.
            String ffmpegPath = "/usr/bin/ffmpeg";

            // .HEIC o .HEIF a .JPG (FOTO)
            if (lower.endsWith(".heic") || lower.endsWith(".heif")) {

                String output = nombreLimpio.replaceAll("\\.(heic|heif)", ".jpg");
                String rutaSalida = RUTA_BASE + output;

                ProcessBuilder pb = new ProcessBuilder(
                        ffmpegPath,
                        "-i", rutaFinal,
                        rutaSalida
                );

                pb.redirectErrorStream(true); // Redirigimos el flujo de la terminal de Ubuntu en la que ejecutamos
                                              // ffmpeg para ver posibles errores en este flujo.
                Process process = pb.start();
                process.waitFor(); // Esperamos a que el flujo de ffmpeg termine.

                destino.delete(); // Borramos el archivo original, porque ya está convertido.

            } // MOV a MP4 (VÍDEO)
            else if (lower.endsWith(".mov")) {

                String output = nombreLimpio.replace(".mov", ".mp4");
                String rutaSalida = RUTA_BASE + output;

                // Le damos al ProcessBuilder los "ingredientes" para construir el comando Linux para
                // transformar dicho archivo. Algo equivalente a:
                // "ffmpeg -i input.mov -c:v libx264 -c:a aac output.mp4", donde:
                //      ffmpeg -> ffmpegPath, es decir, la ubicación del programa ffmpeg.
                //      -i, rutaFinal -> -i input.mov, es decir, el archivo de ENTRADA.
                //      -c:v, libx264 -> Codec y conversión a H264 ESENCIAL para compatibilidad Android -> iOS.
                //      -c:a, aac -> Convertimos el audio (c:a) al estandar universal -> "aac".
                ProcessBuilder pb = new ProcessBuilder(
                        ffmpegPath,
                        "-i", rutaFinal,
                        "-c:v", "libx264",
                        "-c:a", "aac",
                        rutaSalida
                );

                pb.redirectErrorStream(true); // Redirigimos el flujo de la terminal de Ubuntu en la que ejecutamos
                                              // ffmpeg para ver posibles errores en este flujo.
                Process process = pb.start();
                process.waitFor(); // Esperamos a que el flujo de ffmpeg termine.

                destino.delete(); // Borramos el archivo original, porque ya está convertido.
            }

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
