[!Estado del Proyecto](https://shields.io)
> **Nota importante para Reclutadores:** Este proyecto se encuentra actualmente en **fase activa de desarrollo**. Algunas funcionalidades de la interfaz o del backend están siendo refactorizadas o implementadas gradualmente. El repositorio refleja mi flujo de trabajo real y diario.

# VG-CLOUD-SERVER - Proyecto Java Spring Boot
# **CAPA DE SERVIDOR**

Este repositorio corresponde con la capa de servicios de almacenamiento o servidor acorde a la arquitectura establecida para el funcionamiento del proyecto en su totalidad (consultar parte sobre arquitectura del proyecto). Está basado en Java Spring Boot, que a su vez está pensado para ser desplegado en una máquina Ubuntu Server local doméstica, que gestionará las peticiones HTTP pertinentes llegadas desde la parte de cliente para gestión de archivos (ficheros, directorios, música, imágenes, vídeo...), agrupados por usuarios

Para garantizar el funcionamiento esperado del mismo, este proyecto en su totalidad dispone de 3 capas perfectamente diferenciadas:

## Arquitectura de proyecto

1. **Capa de Cliente** (Presente repositorio): Aplicación basada en Flutter/Dart dotada de un sistema de usuarios
2. **Capa Intermedia (API Privada)**: Un backend robusto alojado localmente en mi servidor Ubuntu que gestiona de manera aislada la lógica de negocio y
las conexiones directas con los datos. La API interactúa y gestiona de manera directa y segura las conexiones a una base de datos PostgreSQL alojada en
el propio servidor.
3. **Capa de Servicios de Almacenamiento (Spring Boot)**: Un microservicio dedicado a la gestión de archivos y rutas dentro del
explorador de Linux (`/mnt/hdd/...`), optimizando el rendimiento de lectura/escritura de datos, además de ocuparse de las conversiones necesarias a los
ficheros con el fin de garantizar la compatibilidad total entre sistemas (iOS -> Android, viceversa...).

### Flujo de comunicación cliente - servidor
1. **Recepción de Peticiones (Capa de Transporte)**: El servidor expone una API REST construida sobre **Spring Web** que escucha peticiones HTTP asíncronas provenientes de la capa cliente.
2. **Procesamiento y Lógica de Negocio**: Valida las rutas solicitadas y coordina las operaciones necesarias (lectura, escritura, streaming de datos).
3. **Persistencia e I/O Nativo**: Interactúa directamente con el sistema de archivos del servidor Linux, mapeando de forma segura los directorios físicos y los volúmenes de disco montados (como `/mnt/hdd/archivos`).

> [!NOTE]
> ### Mitigación de Vulnerabilidades (Seguridad Integrada)
> El microservicio implementa una capa estricta de sanitización de rutas para neutralizar ataques de **Path Traversal**, evitando así inyección de comandos de sistema operativo (Estandarizado en el catálogo `Common Weakness Enumeration` con número `CWE-22`). 
> 
> A través de lógica personalizada en la validación de paths, el sistema bloquea y deniega cualquier petición HTTP que intente inyectar secuencias de escape del sistema de archivos de Linux (como `../` o enlaces simbólicos maliciosos). Esto garantiza un entorno multiusuario seguro (*Sandbox*) donde ningún cliente puede acceder a directorios superiores o críticos del servidor Ubuntu, restringiendo el alcance estrictamente a su carpeta asignada.

---

## Tecnologías y Estándares de Industria Utilizados

Este componente actúa como un microservicio especializado dentro de la infraestructura. Su propósito principal es gestionar el ciclo de vida de los archivos físicos y las rutas del sistema operativo **Ubuntu Server**, abstrayendo esta complejidad de la capa cliente mediante una interfaz de comunicación estandarizada.

* **Java & Spring Boot**: Elegido como núcleo de la aplicación por su robustez, rendimiento multihilo nativo y su excelente ecosistema para crear APIs REST corporativas de alta disponibilidad.
* **Spring Web (MVC)**: Implementación de controladores REST (`@RestController`) optimizados para gestionar la serialización de datos y el flujo de respuestas HTTP.
* **Java NIO (New Input/Output)**: Utilización de las librerías modernas de I/O de Java (`java.nio.file`) para realizar operaciones asíncronas y eficientes sobre el disco duro del servidor, garantizando que el consumo de memoria del sistema sea mínimo incluso con archivos pesados. Muy útil y potente a la hora de realizar por ejemplo, borrados recursivos.
* **Arquitectura Orientada a Servicios (SOA)**: Desacoplamiento estricto entre los controladores (los endpoints que reciben el HTTP) y las clases de servicio (donde reside la lógica que toca el disco de Ubuntu), facilitando el mantenimiento y la escalabilidad del código.

## Anexo I: Información adicional sobre montaje de unidades en Ubuntu Server

En mi caso concreto, reutilicé una vieja máquina basada en Windows para su configuración y posterior utilización como servidor Ubuntu.

Esto supuso un inconveniente a la hora de conseguir que el microservicio de Spring Boot pudiera interactuar con el almacenamiento con el que esta máquina contaba.

Es por ello que, con la intención de ayudar con el montaje de estas unidades, adaptadas así por completo a un sistema basado en Ubuntu, indicaré a continuación los pasos a seguir para que todo funcione como se espera:

### 1. Identificación de la unidad física

Primero identificaremos la unidad que queremos montar, para ello utilizaremos el comando ``blkid``, es muy importante que nos quedemos con el identificador UUID.

```bash
# Para identificar el UUID (identificador universal del disco) y su tipo (TYPE) para identificar también el sistema de archivos configurado para esa unidad
sudo blkid
```

### 2. Establecimiento del punto de montaje

Tenemos que crear el punto de montaje, es decir, la ubicación en el sistema de archivos de nuestra máquina Ubuntu donde montaremos dicho disco para que sea accesible desde esa ruta. 
Para ello, en mi caso, he creado la ruta ``mnt/hdd``.

```bash
sudo mkdir -p /mnt/hdd
```

Tenemos también, y esto es importante, que editar el fichero ``fstab``

> [!NOTE]
> El fichero ``fstab`` es el fichero encargado de la gestión de ficheros de Ubuntu, además del encargado del montaje de los volúmenes del mismo al inicio del sistema.

Es por ello que editaremos dicho fichero con el editor nano:

```bash
sudo nano /etc/fstab
```

Y añadiremos una línea correspondiente a la unidad que queremos montar (aquí es donde utilizaremos el UUID que identificamos en el punto 1 de esta guía).

```text
UUID=tu_UUID /mnt/hdd ntfs defaults 0 0
```

> [!NOTE]
> En mi caso yo elegí el sistema ntfs, pero si lo montas como un sistema ext4 asegúrate de sustituír el ultimo 0 por un 2.
```text
UUID=tu_UUID /mnt/hdd ext4 defaults,nofail 0 2
```
> podemos incluir ``nofail`` tanto en este caso como en el otro. Permite que Ubuntu arranque con normalidad incluso si el disco físico se desconecta por error.

Si como yo, has montado la unidad en ntfs, asegúrate de tener instalado el soporte para sistemas Windows ntfs.

```bash
sudo apt install ntfs-3g
```

### 3. Gestión de permisos para Spring Boot

Para que Spring Boot no tenga conflictos con los permisos de lectura y escritura de Linux, los editaremos de la siguiente manera:

```bash
# Asignamos la propiedad al usuario del servidor
sudo chown -R tu_usuario:tu_usuario /mnt/hdd

# Aplicamos permisos totales sobre los ficheros
sudo chmod -R 755 /mnt/hdd
```

### 4. Montaje de unidades

Utilizamos el comando mount:

```bash
# Montaje de unidades
sudo mount -a

# Verificamos que está montado (debemos fijarnos en el nombre del disco y en su ubicación, es decir, /mnt/hdd en nuesto caso)
df -h
```

Si al usar el comando ``df`` aparece nuestra unidad ubicada en la ruta deseada, el proceso habrá concluido.

Recomendaría hacer un reinicio antes de comprobarlo definitivamente con un ``ls``.

```bash
sudo reboot
```

## Anexo II: Convirtiendo Springboot en servicio

Una vez configurado todo (Springboot + unidad física), y nos hayamos cerciorado de que todo funciona, podemos convertir nuestro proyecto Springboot en servicio para que inicie con el sistema (en el futuro, con la app funcionando en diferentes dispositivos, no tendría sentido iniciar manualmente el servicio en nuestra terminal Ubuntu).

### 1. Preparando el proyecto

Antes de nada, debemos editar el fichero ``pom.xml`` para evitar cambios de nombre en el jar, por si modificamos la versión en el mismo fichero cada vez que modificamos el código.

Añadiremos el siguiente elemento dentro de "build".

```xml
<!-- <build> -->
    <finalName>app-service</finalName>
    <!-- <plugins> -->
    <!-- ... -->
    <!-- </plugins> -->
<!-- </build> -->
```

Ahora prepararemos los ficheros para los logs de la consola del servicio. Para ello, podemos abrir una terminal en nuestro propio proyecto, y crear el directorio manualmente (yo lo voy a incluir en el directorio del propio proyecto, en un directorio ``logs``, pero también podría incluirse en un fichero ``application.properties``).

```bash
# En nuestro directorio raíz del proyecto
sudo mkdir -p logs

# Damos los permisos requeridos
sudo chmod -R 755
```

Y podemos compilamos de nuevo, para sobrescribir el jar con el nuevo nombre:

```bash
./mvnw clean package -DskipTests
```

### 2. Fichero .service

Creamos el fichero con nano

```bash
sudo nano /etc/systemd/system/springboot-files.service
```

Pegamos el siguiente contenido de configuración

```ini
# Iniciamos el servicio sólo cuando los servicios de red y postgres funcionen
After=syslog.target network.target postgresql.service

[Service]
# Usuario de Ubuntu
User=tu_usuario
# Directorio de ubicación del .jar de nuestro proyecto Spring Boot
WorkingDirectory=/home/tu_usuario/tu_proyecto_springboot/target
# Indicamos la ruta completa de nuestro .jar, y el puerto en el que este trabaja.
ExecStart=/usr/bin/java -jar /home/tu_usuario/tu_proyecto_springboot/target/app-service.jar --server.port=8081
SuccessExitStatus=143
Restart=always
RestartSec=10
# Para redirigir logs a sus ficheros correspondientes
StandardOutput=append:/home/tu_usuario/tu_proyecto_springboot/logs/application.log
StandardError=append:/home/tu_usuario/tu_proyecto_springboot/logs/errors.log

[Install]
WantedBy=multi-user.target
```

> [!NOTE]
> Recalco que, en mi caso (y seguramente en el tuyo), al contar ya con un servicio trabajando en el puerto 8080 (API intermedia gestora de la base de datos), he cambiado manualmente el puerto en el que trabaja Springboot del 8080, que es el predeterminado, al puerto 8081, tal y como habréis notado en el fichero application.properties del repositorio. En el caso de que quieras modificar dicho puerto de trabajo, no tienes más que modificarlo donde acabo de indicar.

### 3. Poniendo en marcha el servicio

Volvemos a nuestra terminal en Ubuntu, recargamos los daemons y ponemos en marcha el servicio.

```bash
# 1. Recargamos daemons
sudo systemctl daemon-reload

# 2. Habilitar el servicio para que arranque al inicio del sistema
sudo systemctl enable springboot-files.service

# 3. Iniciamos el servicio manualmente
sudo systemctl start springboot-files.service

# 4. (Opcional, pero recomendado) Comprobamos si el servicio está funcionando
sudo systemctl status springboot-files.service
```

## Próximas Implementaciones (Roadmap)

Para consultar el estado actual del proyecto, con un listado de las funcionalidades implementadas y las que están por implementar, consulte el fichero README del proyecto Flutter/Dart correspondiente a la capa cliente.

Link: https://github.com/dvg-projects/VG-CLOUD-CLIENT