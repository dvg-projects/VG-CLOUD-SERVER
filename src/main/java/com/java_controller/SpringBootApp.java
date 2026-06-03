package com.java_controller;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SpringBootApp {

    public static void main(String[] args) {
        SpringApplication.run(SpringBootApp.class, args);
    }

}

// NOTA: Si modificamos el código de nuestro servidor SpringBoot (ya sea esta clase, FileController, o cualquier otro archivo
// existente o por añadir), podemos usar:

// ./mvnw clean package -DskipTests ---> Empaquetar backend
// sudo systemctl restart <servicio_springboot> ----> Para reiniciar el servicio
// sudo systemctl status <servicio_springboot> ----> Para comprobar estado del servicio y ver si funciona o a "cascado"