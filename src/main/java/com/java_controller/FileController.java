package com.java_controller;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/archivos")
public class FileController {

    // 1. FORZAMOS la barra al final del String
    private final String RUTA_BASE = "/mnt/hdd/archivos/";

    // Función auxiliar para obtener la ruta de la carpeta del usuario y evitar que "escape" de ella
    // Cualquier intento de "hackeo" para ir hacia arriba en la jerarquía de Ubuntu se vería truncado por esta función.
    private Path getUsuarioPath(String usuario) {
        if (usuario == null || usuario.trim().isEmpty() || usuario.contains("..")) {
            throw new IllegalArgumentException("Usuario no válido");
        }
        return Paths.get(RUTA_BASE, usuario).normalize();
    }

    // 2. SUBIR ARCHIVO
    @PostMapping("/upload")
    public String upload(@RequestParam("file") MultipartFile file, @RequestParam("usuario") String usuario) {
        try {

            // Primero, si el usuario es nuevo, y no tiene directorio lo creamos.
            Path carpetaUsuario = getUsuarioPath(usuario);
            if (!Files.exists(carpetaUsuario)) {
                Files.createDirectories(carpetaUsuario);
            }

            String nombreLimpio = System.currentTimeMillis() + "_" + file.getOriginalFilename();
            Path destino = carpetaUsuario.resolve(nombreLimpio); // .resolve para contactenar rutas en Java de manera "elegante y moderna".

            Files.copy(file.getInputStream(), destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

            // --- PROCESAMIENTO FFMPEG ---
            // Convertimos ficheros a formatos convencionales para que estos sean visualizables tanto en Android como en iOS.
            String lower = nombreLimpio.toLowerCase();
            String ffmpegPath = "/usr/bin/ffmpeg";

            if (lower.endsWith(".heic") || lower.endsWith(".heif")) {
                String output = nombreLimpio.replaceAll("\\.(heic|heif)", ".jpg");
                Path rutaSalida = carpetaUsuario.resolve(output);

                ProcessBuilder pb = new ProcessBuilder(ffmpegPath, "-i", destino.toString(), rutaSalida.toString());
                pb.redirectErrorStream(true);
                Process process = pb.start();
                process.waitFor();

                Files.delete(destino);
            } else if (lower.endsWith(".mov")) {
                String output = nombreLimpio.replace(".mov", ".mp4");
                Path rutaSalida = carpetaUsuario.resolve(output);

                ProcessBuilder pb = new ProcessBuilder(
                        ffmpegPath, "-i", destino.toString(),
                        "-c:v", "libx264", "-c:a", "aac", rutaSalida.toString()
                );
                pb.redirectErrorStream(true);
                Process process = pb.start();
                process.waitFor();

                Files.delete(destino);
            }

            return "OK";

        } catch (Exception e) {
            e.printStackTrace();
            return "Error: " + e.getMessage();
        }
    }

    // 3. LISTAR ARCHIVOS (Filtrado por usuario, de ahí que pidamos su nombre)
    @GetMapping
    public List<String> list(@RequestParam("usuario") String usuario) {
        try {
            Path carpetaUsuario = getUsuarioPath(usuario);
            if (!Files.exists(carpetaUsuario)) {
                return List.of();
            }
            String[] lista = carpetaUsuario.toFile().list();
            return lista != null ? Arrays.asList(lista) : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    // 4. DESCARGAR ARCHIVO (Limitado a su carpeta)
    @GetMapping("/{filename}")
    public ResponseEntity<Resource> getFile(@PathVariable String filename, @RequestParam("usuario") String usuario) throws IOException {
        Path carpetaUsuario = getUsuarioPath(usuario);
        Path archivoPath = carpetaUsuario.resolve(filename).normalize();

        // Seguridad: Verificamos que el archivo resultante sigue estando dentro de la carpeta del usuario
        if (!archivoPath.startsWith(carpetaUsuario) || !Files.exists(archivoPath)) {
            return ResponseEntity.notFound().build();
        }

        Resource resource = new UrlResource(archivoPath.toUri());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(resource);
    }

    // 5. CREAR DIRECTORIO (Aguas abajo de su usuario)
    @PostMapping("/folder")
    public ResponseEntity<String> createFolder(@RequestParam("usuario") String usuario, @RequestParam("folderName") String folderName) {
        try {
            Path carpetaUsuario = getUsuarioPath(usuario);
            Path nuevaCarpeta = carpetaUsuario.resolve(folderName).normalize();

            if (!nuevaCarpeta.startsWith(carpetaUsuario)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Acción no permitida");
            }

            Files.createDirectories(nuevaCarpeta);
            return ResponseEntity.ok("Carpeta creada");
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error: " + e.getMessage());
        }
    }

    // 6. BORRAR ARCHIVO O DIRECTORIO RECURSIVAMENTE
    @DeleteMapping("/delete")
    public ResponseEntity<String> delete(@RequestParam("usuario") String usuario, @RequestParam("filename") String filename) {
        try {
            Path carpetaUsuario = getUsuarioPath(usuario);
            Path destino = carpetaUsuario.resolve(filename).normalize();

            // Medida de seguridad por si lo que fuese, la variable que representa al destino "viajase vacía", y el directorio a eliminar por
            // lo tanto acabase apuntando a nuestro directorio de usuario, evitar borrarlo.
            if (destino.equals(carpetaUsuario)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No puedes borrar tu carpeta raíz");
            }

            // Seguridad: Verificamos que el archivo resultante sigue estando dentro de la carpeta del usuario
            if (!destino.startsWith(carpetaUsuario) || !Files.exists(destino)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Acción no permitida o archivo no existe");
            }

            // BORRADO RECURSIVO
            // Caminamos por el árbol de archivos desde el archivo/carpeta seleccionado
            Files.walk(destino)
                    // Ordenamos en reversa para borrar primero los archivos y luego las carpetas que los contenían
                    .sorted(java.util.Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(java.io.File::delete);

            return ResponseEntity.ok("Borrado exitosamente");
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error: " + e.getMessage());
        }
    }
}