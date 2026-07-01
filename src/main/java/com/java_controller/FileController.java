package com.java_controller;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RestController
@RequestMapping("/archivos")
public class FileController {

    // 1. FORZAMOS la barra al final del String
    private final String RUTA_BASE = "/mnt/hdd/archivos/";

    // Función auxiliar para obtener la ruta de la carpeta del usuario y evitar que
    // "escape" de ella
    // Cualquier intento de "hackeo" para ir hacia arriba en la jerarquía de Ubuntu
    // se vería truncado por esta función.
    private Path getUserPath(String usuario) {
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
            Path carpetaUsuario = getUserPath(usuario);
            if (!Files.exists(carpetaUsuario)) {
                Files.createDirectories(carpetaUsuario);
            }

            String nombreLimpio = System.currentTimeMillis() + "_" + file.getOriginalFilename();
            Path destino = carpetaUsuario.resolve(nombreLimpio); // .resolve para contactenar rutas en Java de manera
                                                                 // "elegante y moderna".

            Files.copy(file.getInputStream(), destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

            // --- PROCESAMIENTO FFMPEG ---
            // Convertimos ficheros a formatos convencionales para que estos sean
            // visualizables tanto en Android como en iOS.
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
                        "-c:v", "libx264", "-c:a", "aac", rutaSalida.toString());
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
            Path carpetaUsuario = getUserPath(usuario);
            if (!Files.exists(carpetaUsuario)) {
                return List.of();
            }
            String[] lista = carpetaUsuario.toFile().list();
            return lista != null ? Arrays.asList(lista) : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    // 4.1. DESCARGAR ARCHIVO (Limitado a su carpeta)
    @GetMapping("/{filename}")
    public ResponseEntity<Resource> getFile(@PathVariable String filename, @RequestParam("usuario") String usuario)
            throws IOException {
        Path userDir = getUserPath(usuario);
        Path filePath = userDir.resolve(filename).normalize();

        // Seguridad: Verificamos que el archivo resultante sigue estando dentro de la
        // carpeta del usuario
        if (!filePath.startsWith(userDir) || !Files.exists(filePath)) {
            return ResponseEntity.notFound().build();
        }

        Resource resource = new UrlResource(filePath.toUri());

        // Hacemos que Java lea la extensión (ej: ".mp3") y averigue que su tipo es "audio/mpeg", o el formato que sea...
        String contentType = Files.probeContentType(filePath);

        // En caso de que el tipo de fichero NO SEA RECONOCIDO, lo mandamos en un formato "seguro".
        if (contentType == null) {
            contentType = "application/octet-stream";
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType)) // Le pasamos el contenido correspondiente al tipo de fichero leído.
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(resource);
    }

    // 4.2. DESCARGAR ARCHIVOS EN FORMATO ZIP (Para el caso en que se descarguen varios archivos)
    @GetMapping("/descargar-zip")
    public ResponseEntity<Resource> downloadZipStructure(
            @RequestParam("usuario") String usuario,
            @RequestParam("elementos") List<String> filesToZip) throws IOException {

        // El punto de partida es siempre la raíz del hdd de ese usuario en Ubuntu
        Path userDir = getUserPath(usuario);

        // Creamos un archivo ZIP temporal en el servidor
        Path temporalZipPath = Files.createTempFile("cloud-pack-", ".zip");

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(temporalZipPath.toFile()))) {
            // Iteramos sobre cada fichero seleccionado a comprimir
            for (String relativePathElement : filesToZip) {
                // .resolve() procesa correctamente subrutas como "carpeta/subcarpeta/foto.jpg"
                Path elementPath = userDir.resolve(relativePathElement).normalize();

                // Seguridad: Verificamos que no escape del home del usuario
                if (!elementPath.startsWith(userDir) || !Files.exists(elementPath)) {
                    continue;
                }

                // Llamamos al método recursivo pasando la ruta relativa original para mantener
                // el árbol dentro del ZIP.
                // De esta manera, dará igual donde se encuentren los ficheros. Si se seleccionan irán al ZIP.
                // (Aunque esto se explica mejor en los comentarios de la propia función "recursiveElementCompression")
                recursiveElementCompression(elementPath, relativePathElement, zos, userDir);
            }
        }

        Resource resource = new UrlResource(temporalZipPath.toUri());

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"descarga_cloud.zip\"")
                .body(resource);
    }

    // Método auxiliar para empaquetar directorios completos de Ubuntu de forma
    // recursiva
    private void recursiveElementCompression(Path actualElement, String logicName, ZipOutputStream zos,
            Path rootDir) throws IOException {
        if (Files.isDirectory(actualElement)) {
            try (var stream = Files.list(actualElement)) {
                for (Path subPath : stream.toList()) {
                    String subElementName = rootDir.relativize(subPath).toString();

                    // Utilizamos la "magia" de la recursividad con la finalidad de determinar si a su vez,
                    // el sub archivo (contenido en un directorio en este caso), se trata de un fichero o,
                    // una vez más, de un directorio con sub-ficheros o sub-directorios. De esta manera repetimos
                    // el proceso para el posible directorio contenido (que tenga a su vez, directorios o ficheros en su
                    // interior...)

                    // Habrá un punto en el que el archivo "evaluado" sea un fichero, y cuando eso ocurra, irá directo al "else".
                    recursiveElementCompression(subPath, subElementName, zos, rootDir);
                }
            }
        } else {
            // Una vez nos aseguramos se trata de un fichero y no un directorio, instanciamos
            // una nueva entrada al ZIP, para "diferenciar" los ficheros dentro del ZIP.
            // EN RESUMEN: Aquí "zipEntry" las hace de "separador" entre ficheros, porque el flujo que lleva
            // al archivo ZIP es siempre el mismo, el que nos llega desde el try.
            ZipEntry zipEntry = new ZipEntry(logicName);
            zos.putNextEntry(zipEntry);

            // Y copiamos el elemento actual por medio del flujo que se nos envía desde el try.
            // Este flujo no cambia, lo único que hacemos con zipEntry es indicar: "Oye, te mando otro
            // fichero"
            Files.copy(actualElement, zos);
            zos.closeEntry(); // Y al cerrarlo estamos diciéndole "Ya he terminado de escribir este fichero concreto".
        }
    }

    // 5. CREAR DIRECTORIO (Aguas abajo de su usuario)
    @PostMapping("/folder")
    public ResponseEntity<String> createFolder(@RequestParam("usuario") String usuario,
            @RequestParam("folderName") String folderName) {
        try {
            Path carpetaUsuario = getUserPath(usuario);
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
    public ResponseEntity<String> delete(@RequestParam("usuario") String usuario,
            @RequestParam("filename") String filename) {
        try {
            Path carpetaUsuario = getUserPath(usuario);
            Path destino = carpetaUsuario.resolve(filename).normalize();

            // Medida de seguridad por si lo que fuese, la variable que representa al
            // destino "viajase vacía", y el directorio a eliminar por
            // lo tanto acabase apuntando a nuestro directorio de usuario, evitar borrarlo.
            if (destino.equals(carpetaUsuario)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No puedes borrar tu carpeta raíz");
            }

            // Seguridad: Verificamos que el archivo resultante sigue estando dentro de la
            // carpeta del usuario
            if (!destino.startsWith(carpetaUsuario) || !Files.exists(destino)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Acción no permitida o archivo no existe");
            }

            // BORRADO RECURSIVO
            // Caminamos por el árbol de archivos desde el archivo/carpeta seleccionado
            Files.walk(destino)
                    // Ordenamos en reversa para borrar primero los archivos y luego las carpetas
                    // que los contenían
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