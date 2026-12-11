# Atención con prioridad en el cuerpo de guardia de un policlínico

Aplicación de escritorio en **JavaFX** para organizar la atención de pacientes que llegan sin cita. El sistema mantiene una **cola de prioridad propia** y conserva las llegadas, las reclasificaciones y las atenciones en **PostgreSQL** mediante JDBC.

Proyecto de curso del **Equipo 08**, ejercicio 31 de Ingeniería de Software II.

## Contenido

1. [Sobre el proyecto](#1-sobre-el-proyecto)
2. [Funcionalidades](#2-funcionalidades)
3. [Cómo comenzar](#3-cómo-comenzar)
4. [Uso de la aplicación](#4-uso-de-la-aplicación)
5. [Estructura del proyecto y capas](#5-estructura-del-proyecto-y-capas)
6. [Estructuras de datos](#6-estructuras-de-datos)
7. [Ingeniería de software y diagramas](#7-ingeniería-de-software-y-diagramas)
8. [Base de datos](#8-base-de-datos)
9. [Pruebas](#9-pruebas)
10. [Ayuda](#10-ayuda)
11. [Integrantes del equipo](#11-integrantes-del-equipo)

## 1. Sobre el proyecto

### Enunciado

El cuerpo de guardia de un policlínico necesita registrar a los pacientes sin cita, clasificarlos por prioridad, llamar al siguiente y documentar el resultado de la atención. Dirección consulta los datos de cada guardia para conocer las llegadas y las atenciones realizadas.

### Requisitos técnicos

- Aplicación de escritorio en español con Java 17 o superior y JavaFX.
- Cola de prioridad sobre una lista enlazada propia, con nodos y referencias.
- Persistencia en PostgreSQL mediante JDBC y consultas parametrizadas.
- Paquetes separados para modelo, estructuras de datos, acceso a datos, servicio e interfaz.
- Validación de entradas y contraseñas almacenadas como hashes PBKDF2 con HMAC-SHA-256 y sal aleatoria.

### Problemática

Las anotaciones manuales dificultan ordenar la atención cuando llegan pacientes de distinta prioridad y detectar esperas prolongadas. También complican recuperar el historial de una llegada y obtener estadísticas al cerrar la guardia.

### Qué resuelve la aplicación

La sala muestra el orden de atención, el tiempo de espera y las alertas. Cada reclasificación conserva su historial y la hora original de llegada. La guardia se puede consultar después por nivel de triaje, diagnóstico o destino.

### Asignaturas involucradas

| Área | Aporte |
| --- | --- |
| Ingeniería de Software II | Requisitos, casos de uso, diseño, diagramas en Enterprise Architect y casos de prueba. |
| Estructuras de datos | Implementación y pruebas de una cola de prioridad sobre una lista enlazada propia. |
| Bases de datos | Diagrama entidad-relación, modelo relacional, restricciones y consultas PostgreSQL. |

## 2. Funcionalidades

| Rol | Acciones |
| --- | --- |
| Enfermería de triaje | Buscar o registrar pacientes, registrar llegadas, consultar la espera y reclasificar a mayor prioridad. |
| Medicina de guardia | Consultar la espera, llamar al siguiente paciente y finalizar su atención con diagnóstico, tratamiento y destino. La remisión exige diagnóstico presuntivo. |
| Dirección | Consultar siete reportes por guardia, entre ellos llegadas por nivel y atenciones por diagnóstico y destino. |

- La cola atiende primero rojo, después amarillo y luego verde. Dentro de un nivel tienen preferencia las embarazadas y las personas mayores de 75 años cumplidos al llegar. A igual preferencia, se ordena por hora y después por número de llegada.
- La sala agrupa las llegadas por nivel, muestra colores, tiempos y símbolos de preferencia, y anima el cambio de posición al reclasificar. Una espera amarilla genera alerta al superar 30 minutos y una verde al superar dos horas.
- Se admite una sola llegada **En espera** por paciente. El médico puede llamar cuando no tiene atenciones abiertas. El botón **Actualizar** recupera cambios de otros puestos.
- Cada guardia abarca desde las 07:00 hasta antes de las 07:00 del día siguiente. Las llegadas pendientes conservan la guardia y la hora originales.

## 3. Cómo comenzar

### Requisitos previos

- JDK 17 o superior, Maven y PowerShell para los comandos de esta guía.
- Un servidor PostgreSQL con el cliente `psql` disponible en la terminal. La cuenta usada para preparar la demostración debe poder crear bases de datos.
- Enterprise Architect 13.5 para abrir el modelo editable, si deseas consultarlo.

### Paso 1. Descargar el proyecto

Clona el repositorio o descarga el ZIP desde GitHub. Ejecuta los pasos siguientes desde la raíz del proyecto.

```powershell
git clone https://github.com/whoislaura/guardia-policlinico.git
cd guardia-policlinico
```

### Paso 2. Crear la base y cargar la demostración

Ajusta el servidor, el puerto y el usuario de PostgreSQL si tu instalación usa otros valores. Carga [el esquema](db/01_creacion.sql) y [los datos de ejemplo](db/02_datos_ejemplo.sql) en una base nueva. El resultado final muestra las fechas de guardia de la demo y los totales de cada una.

```powershell
$pgServidor = '127.0.0.1'
$pgPuerto = 5432
$pgUsuario = 'postgres'
$pgConexion = @('-h', $pgServidor, '-p', "$pgPuerto", '-U', $pgUsuario)

psql -X @pgConexion -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE policlinico_demo'
if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear la base de demostración.' }
psql -X @pgConexion -d policlinico_demo -v ON_ERROR_STOP=1 -f db/01_creacion.sql -f db/02_datos_ejemplo.sql
if ($LASTEXITCODE -ne 0) { throw 'No se pudieron cargar el esquema y los datos de ejemplo.' }
```

### Ejecutar la aplicación JavaFX

En la misma sesión de PowerShell, configura la conexión e inicia la aplicación con Maven. Introduce las credenciales de PostgreSQL en el cuadro de diálogo. Para entrar después en la ventana JavaFX, usa una de las [cuentas de demostración](#cuentas-de-demostración).

```powershell
$env:PG_URL = "jdbc:postgresql://$($pgServidor):$pgPuerto/policlinico_demo"
$credencial = Get-Credential -UserName $pgUsuario -Message 'Cuenta de PostgreSQL para la aplicación'
$env:PG_USUARIO = $credencial.UserName
$env:PG_CLAVE = $credencial.GetNetworkCredential().Password
try { mvn javafx:run } finally { Remove-Item Env:PG_CLAVE }
```

## 4. Uso de la aplicación

### Cuentas de demostración

Los datos de ejemplo crean las tres cuentas y marcan las llegadas demo para el contador de la sala. La clave es **`DemoGuardia2026`** para las tres. Estas credenciales son para la base de demostración.

| Cuenta | Rol | Acceso principal |
| --- | --- | --- |
| `demo_enfermeria` | Enfermería | Sala de espera y registro de llegadas. |
| `demo_medico` | Medicina, vinculada a `M01` | Llamado y cierre de atenciones. |
| `demo_direccion` | Dirección | Reportes de guardia. |

### Recorrido de ejemplo

1. Entra como enfermería y abre **Sala de espera**. Al abrir JavaFX, los contadores de las llegadas precargadas que siguen en espera parten de **5 a 20 minutos** en la sala demo. El tiempo de las llegadas que registres se cuenta desde su registro. La roja está al frente y la embarazada va antes que el otro paciente amarillo. Para ver el desplazamiento, selecciona la llegada #1 y reclasifícala de verde a amarillo.
2. Cierra sesión y entra como médico. Pulsa **Llamar siguiente**, registra el diagnóstico, el tratamiento y el destino, y finaliza la atención.
3. Cierra sesión y entra como dirección. En **Reportes**, selecciona una fecha de la columna `fecha_guardia_demo` que mostró el script al cargar. Si la carga abarca dos guardias, consulta ambas para ver todas las llegadas y elige la que muestra atenciones finalizadas para los reportes de diagnóstico o destino.

## 5. Estructura del proyecto y capas

```text
├── pom.xml                          Configuración de Maven
├── src/
│   ├── main/
│   │   ├── java/cu/policlinico/     Paquetes Java de la aplicación
│   │   └── resources/vistas/        Vistas FXML y recursos visuales
│   └── test/java/cu/policlinico/     Pruebas JUnit
├── db/                              Esquema, datos de ejemplo y consultas
├── docs/
│   └── diagramas/                   Exportaciones PNG
└── ea/                              Modelo editable de Enterprise Architect
```

| Paquete | Responsabilidad |
| --- | --- |
| `modelo` | Pacientes, llegadas, niveles de triaje y estados. |
| `estructuras` | Cola de prioridad y lista enlazada propia. |
| `datos` | Contratos DAO, operaciones JDBC y consultas de reportes. |
| `servicio` | Autenticación, autorización, reglas de guardia y recuperación de la cola. |
| `interfaz` | Pantallas JavaFX, navegación y adaptador de texto. La clase principal es `GuardiaFx`. |

### Uso del núcleo desde Java

Este ejemplo usa los mismos parámetros de conexión de la aplicación. El llamador obtiene `nombreUsuario` y `contrasenaComoCharArray` de la cuenta de aplicación.

```java
PGSimpleDataSource ds = new PGSimpleDataSource();
ds.setURL(System.getenv("PG_URL"));
ds.setUser(System.getenv("PG_USUARIO"));
ds.setPassword(System.getenv("PG_CLAVE"));

ServicioAutenticacion acceso = new ServicioAutenticacion(new UsuarioJdbcDAO(ds));
try (Sesion sesion = acceso.autenticar(nombreUsuario, contrasenaComoCharArray)) {
    ServicioGuardia servicio = new ServicioGuardia(new LlegadaJdbcDAO(ds), sesion,
            Clock.system(ZoneId.of("America/Havana")));
    ControladorGuardia controlador = new ControladorGuardia(servicio);
    System.out.println(controlador.consultarEspera());
}
```

`PGSimpleDataSource` pertenece a `org.postgresql.ds`, `Clock` y `ZoneId` a `java.time`, y las demás clases a los paquetes `datos`, `servicio` e `interfaz` de `cu.policlinico`.

## 6. Estructuras de datos

`ColaPrioridad` ordena las llegadas sobre una lista simplemente enlazada propia. `IList<E>` define sus operaciones, `LinkedList<E>` conserva el primer nodo y el tamaño, y cada `Node<E>` guarda un elemento y la referencia al siguiente.

| Operación | Cómo funciona | Costo |
| --- | --- | --- |
| Insertar | Comprueba duplicados y recorre la lista hasta la posición que corresponde. | O(n) |
| Buscar por carné | Recorre los nodos hasta encontrar la llegada. | O(n) |
| Reclasificar | Valida el aumento de prioridad y reinserta la llegada en su nueva posición local. | O(n) |
| Consultar o extraer el frente | Lee o retira el primer nodo. | O(1) |
| Consultar tamaño o si está vacía | Usa el contador de elementos. | O(1) |

El llamado desde la aplicación selecciona al paciente dentro de una transacción PostgreSQL. El servicio reconstruye la cola local después de confirmar los cambios.

## 7. Ingeniería de software y diagramas

El diseño desarrolla la **reclasificación de una llegada** a través de las capas de la aplicación. El [modelo editable](ea/Guardia_IS2.eap) incluye también el dominio y los estados de llegada.

### Documentación

1. [Casos de uso y requisitos](docs/1_casos_de_uso.md)
2. [Diseño de la reclasificación y operaciones de la cola](docs/2_diseno.md)
3. [Diseño de la base de datos](docs/3_base_de_datos.md)
4. [Casos de prueba](docs/4_casos_de_prueba.md)
5. [Guía del modelo en Enterprise Architect](docs/5_enterprise_architect.md)

| Diagrama | Imagen |
| --- | --- |
| Casos de uso del sistema | [Casos de uso](docs/diagramas/1_casos_de_uso.png) |
| Clases de diseño | [Clases](docs/diagramas/2_clases.png) |
| Secuencia de reclasificación | [Reclasificación](docs/diagramas/3_secuencia.png) |
| Entidad-relación | [Modelo conceptual](docs/diagramas/4_entidad_relacion.png) |
| Modelo físico de PostgreSQL | [Modelo físico](docs/diagramas/5_modelo_fisico.png) |
| Secuencia para insertar una llegada | [Inserción](docs/diagramas/6_secuencia_insertar.png) |
| Secuencia para consultar y extraer el frente | [Consulta y extracción](docs/diagramas/7_secuencia_frente_extraer.png) |

![Diagrama de casos de uso del cuerpo de guardia](docs/diagramas/1_casos_de_uso.png)

## 8. Base de datos

El modelo relacional de PostgreSQL tiene 11 tablas para pacientes, médicos, guardias, usuarios, llegadas, reclasificaciones, atenciones y catálogos. Las claves foráneas vinculan cada visita con el paciente y la guardia correspondientes. PostgreSQL comprueba los valores y las referencias mediante restricciones. Java valida las transiciones de estado y guarda juntos los cambios de llegada y atención mediante transacciones JDBC. Un índice único parcial impide que el mismo paciente tenga dos llegadas en espera.

| Script | Contenido |
| --- | --- |
| [01_creacion.sql](db/01_creacion.sql) | Tablas, catálogos, restricciones e índice. |
| [02_datos_ejemplo.sql](db/02_datos_ejemplo.sql) | Guardia de muestra, llegadas, atenciones y cuentas demo con sus hashes. |
| [03_consultas.sql](db/03_consultas.sql) | Ocho consultas de estadísticas y alertas. Los reportes eligen la guardia más reciente con atenciones finalizadas o, si todavía no hay, la más reciente con llegadas. |

## 9. Pruebas

Desde la raíz del repositorio, ejecuta:

```powershell
mvn test
```

Para incluir las cuatro pruebas de integración, define `PG_TEST_URL` con una URL JDBC a una base de prueba y una cuenta con permiso para crear y eliminar esquemas. Maven guarda los resultados en `target/surefire-reports/`.

JUnit cubre la lista y la cola vacías y con un solo elemento, el orden de prioridad, los límites de alerta, la validación del registro, la autenticación, la persistencia y el llamado simultáneo. En la última verificación registrada pasaron **59 de 59 pruebas** con PostgreSQL 16.4. [Escenarios y resultados](docs/4_casos_de_prueba.md)

## 10. Ayuda

- **Falla la conexión.** Comprueba que PostgreSQL esté en marcha y que el host, el puerto y la base de `PG_URL` coincidan con tu instalación. Usa la cuenta del servidor PostgreSQL en `PG_USUARIO` y `PG_CLAVE`.
- **JavaFX muestra «Usuario o contraseña incorrectos».** Usa una cuenta de demostración con su clave y comprueba que `02_datos_ejemplo.sql` se ejecutó correctamente en la misma base a la que apunta `PG_URL`.
- **El reporte de ejemplo está vacío.** Selecciona una fecha de `fecha_guardia_demo` que corresponda al tipo de reporte. La carga puede repartir las llegadas entre dos guardias cerca de las 07:00.
- **La terminal no encuentra `psql`.** Comprueba que tengas instalado el cliente y que su directorio esté disponible en la variable `PATH`.

## 11. Integrantes del equipo

**Equipo 08** · Ingeniería Informática

- Laura García Miguel
- Reynaldo A. Ramos Alvarez
- Anyelo Monterrey
- Carlos Daniel Hernandez Diaz
- Alejandro Martinez Gonzalez
