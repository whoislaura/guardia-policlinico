# Atención con prioridad en el cuerpo de guardia de un policlínico

Proyecto de curso del **Equipo 08**, ejercicio 31. Organiza la atención de pacientes que llegan sin cita, mantiene una cola de espera por prioridad y deja constancia de cada llegada, reclasificación y atención en PostgreSQL. Los datos registrados permiten consultar estadísticas de la guardia.

## Funcionamiento

1. La enfermera de triaje inicia sesión, registra al paciente y su llegada e indica el motivo de consulta, el nivel y si es una paciente embarazada. La llegada entra en estado **En espera**.
2. La cola ordena por nivel (**rojo → amarillo → verde**). Dentro del mismo nivel, tienen preferencia las embarazadas y las personas mayores de 75 años cumplidos al llegar. Si la preferencia es la misma, se atiende primero a quien llegó antes. El número de llegada resuelve empates exactos de fecha y hora.
3. Mientras una llegada está en espera, la enfermera puede reclasificarla a un nivel de mayor prioridad. Se registra el motivo y se mantiene la fecha y la hora originales.
4. El médico llama al siguiente paciente. PostgreSQL selecciona la llegada de mayor prioridad y, en una transacción, guarda el inicio de atención y cambia el estado a **En atención**.
5. El médico finaliza la atención con diagnóstico, tratamiento y destino. Los destinos son alta, remisión al hospital e ingreso en observación. La remisión exige un diagnóstico presuntivo. La llegada pasa a **Atendido**.
6. Los scripts de consulta ofrecen estadísticas por guardia y alertas para pacientes amarillos con **más de 30 minutos** de espera y verdes con **más de 2 horas**. El cálculo usa la hora original de llegada.

Una persona puede tener una sola llegada **En espera**. Puede registrar una nueva si la anterior está **En atención**. Cada guardia empieza a las **07:00** y termina a las **07:00** del día siguiente. Una llegada exactamente a las 07:00 se asigna a la nueva guardia. Los pendientes siguen en la cola y conservan su hora y guardia de origen.

El servicio recupera la espera al iniciar y reconstruye la cola desde PostgreSQL después de confirmar los cambios. Si un cambio se guarda pero falla la recarga de la espera, el controlador informa que la operación se confirmó y el servicio exige actualizar la cola antes de continuar.

## Especificaciones y alcance

- Java **17 o superior** y Maven **3**. Las clases están directamente en `src/` y las pruebas en `test/`, sin declaraciones de paquete ni hilos creados por el código. Las responsabilidades se separan por clases.
- PostgreSQL con JDBC **42.7.5** y consultas parametrizadas. El esquema protege la integridad con claves, restricciones, disparadores y un índice único para impedir dos llegadas en espera del mismo paciente.
- JUnit **5.10.2** para pruebas de la estructura de datos, el controlador, el servicio, la autenticación y la persistencia. La integración se verificó con PostgreSQL **16.4**.
- Cola de prioridad implementada con una lista simplemente enlazada propia, basada en el material de clase `LinkedList.pdf`. Utiliza `IList<E>`, `LinkedList<E>` y `Node<E>` sin colecciones de Java para representar la espera. Insertar, buscar y reclasificar cuesta O(n). Consultar o extraer el frente y consultar el tamaño cuesta O(1).
- Autenticación mediante PBKDF2 con HMAC-SHA-256 y sal aleatoria. La cuenta de enfermería registra y reclasifica. La cuenta de médico llama y finaliza atenciones. El director está previsto como usuario de las estadísticas, que actualmente se consultan mediante SQL.
- La entrega actual proporciona un controlador no gráfico con validaciones y mensajes en español. El enunciado solicita una aplicación Swing o JavaFX con una sala de espera por colores, símbolos de preferencia, tiempo visible y animación al reclasificar. La interfaz gráfica y los reportes visuales están aplazados. La organización sin paquetes es una decisión del proyecto que difiere de ese mismo enunciado.

[Enunciado del ejercicio](Equipo_08_Atencion_con_prioridad_en_el_cuerpo_de_guardia_de_un_policli.md) · [Plan de desarrollo](output/pdf/analisis_y_plan_proyecto_policlinico.pdf)

## Clases del proyecto

| Clase o tipo | Responsabilidad |
| --- | --- |
| [`Paciente`](src/Paciente.java) | Representa al paciente, valida su carné de 11 dígitos y calcula la edad en una fecha. |
| [`Llegada`](src/Llegada.java) | Registro inmutable de la llegada. Calcula la preferencia y valida y aplica la reclasificación. |
| [`NivelTriaje`](src/NivelTriaje.java) | Define rojo, amarillo y verde y su orden de prioridad. |
| [`EstadoLlegada`](src/EstadoLlegada.java) | Define los estados en espera, en atención y atendido. |
| [`IList<E>`](src/IList.java) | Declara las operaciones de añadir, eliminar, consultar, medir y vaciar una lista. |
| [`Node<E>`](src/Node.java) | Guarda un elemento y la referencia al nodo siguiente. |
| [`LinkedList<E>`](src/LinkedList.java) | Implementa la lista simplemente enlazada con un primer nodo y un contador de elementos. |
| [`ColaPrioridad`](src/ColaPrioridad.java) | Mantiene las llegadas ordenadas en una lista propia. Controla duplicados, búsqueda, extracción y reclasificación. |
| [`LlegadaDAO`](src/LlegadaDAO.java) | Define el contrato para cargar la espera y persistir las operaciones de guardia. |
| [`LlegadaJdbcDAO`](src/LlegadaJdbcDAO.java) | Implementa el contrato con PostgreSQL y coordina las escrituras e historial en transacciones. |
| [`UsuarioCuenta`](src/UsuarioCuenta.java) | Datos persistidos de una cuenta, incluido el hash, el rol y el código de médico cuando corresponde. |
| [`UsuarioDAO`](src/UsuarioDAO.java) | Define la búsqueda de una cuenta activa por nombre de usuario. |
| [`UsuarioJdbcDAO`](src/UsuarioJdbcDAO.java) | Busca en PostgreSQL las cuentas activas mediante JDBC. |
| [`ServicioAutenticacion`](src/ServicioAutenticacion.java) | Genera y verifica hashes de contraseña y abre sesiones para cuentas válidas. |
| [`Sesion`](src/Sesion.java) | Representa una sesión activa, comprueba el rol autorizado y permite cerrar el acceso. |
| [`ServicioGuardia`](src/ServicioGuardia.java) | Aplica los permisos y las reglas de negocio, coordina la persistencia y recupera la cola. |
| [`ControladorGuardia`](src/ControladorGuardia.java) | Recibe entradas de texto, invoca el servicio y devuelve mensajes de resultado o error en español. |
| [`OperacionConfirmadaException`](src/OperacionConfirmadaException.java) | Distingue una operación guardada cuyo resultado no pudo recargarse en la cola local. |

## Vista previa JavaFX

Ejecuta `mvn javafx:run` desde la raíz, también desde la terminal de IntelliJ. Usa `enfermeria`, `medico` o `direccion` como usuario y `demo` como clave. Para precargar una ficha de ejemplo en el registro, busca el carné `00000000015`.

La vista previa usa datos ficticios en memoria para revisar las pantallas y la navegación. Las vistas están en `vistas/` y el punto de entrada es `GuardiaFxPreview`. Esta etapa precede a la integración de JavaFX con los servicios y PostgreSQL.

## Configuración y uso del núcleo

Abre en IntelliJ IDEA la carpeta que contiene `pom.xml`, importa el proyecto como Maven y selecciona un JDK 17 o superior. Desde esa misma carpeta, ejecuta `mvn package` para compilar, probar y empaquetar el núcleo Java. El proyecto se utiliza mediante sus clases, ya que todavía no tiene una aplicación interactiva.

Crea una base PostgreSQL de prueba y ejecuta [el esquema](output/is2/01_creacion.sql) y luego [los datos de ejemplo](output/is2/02_datos_ejemplo.sql). Para usar las operaciones con una sesión, crea una cuenta activa en la tabla `usuario` con el hash devuelto por `ServicioAutenticacion.generarHash(char[])`, un nombre y el rol correspondiente. Si el rol es `MEDICO`, vincúlalo con un código de la tabla `medico`. Los datos de ejemplo incluyen el médico `M01`.

Configura el `DataSource` con una URL JDBC y las credenciales de PostgreSQL. Este ejemplo toma la configuración de las variables de entorno `PG_URL`, `PG_USUARIO` y `PG_CLAVE`. `nombreUsuario` y `contrasenaComoCharArray` representan las credenciales de la cuenta de la aplicación, que se leen en el código llamador.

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

El ejemplo usa `PGSimpleDataSource` del paquete `org.postgresql.ds` y las clases `Clock` y `ZoneId` de `java.time`. Para los reportes, ejecuta [las ocho consultas SQL](output/is2/03_consultas.sql). Las consultas por guardia traen una fecha de ejemplo que puedes sustituir por el inicio del turno que quieras consultar.

## Pruebas y diseño

Desde la raíz, ejecuta:

```powershell
mvn test
```

Las pruebas unitarias cubren lista y cola vacías, un elemento, inserción, extracción, prioridad, reclasificación, validaciones, permisos y errores de persistencia. Para ejecutar también `PostgreSQLIntegracionTest`, define `PG_TEST_URL` con una URL JDBC hacia una base de prueba cuya cuenta pueda crear esquemas. La prueba crea y elimina su propio esquema y usa datos sintéticos. Maven deja los resultados en `target/surefire-reports/`.

- [Verificación de PostgreSQL](output/is2/VERIFICACION_POSTGRESQL.md).
- [Modelo de Enterprise Architect](output/is2/Guardia_IS2.eap) con casos de uso, dominio, estados, diseño de reclasificación, tablas y consultas.
- [Análisis de Ingeniería de Software II](output/is2/analisis_is2.md) con requisitos, reglas, escenarios y casos de prueba.

## Equipo

**Equipo 08** · Ingeniería Informática

- Laura García Miguel
- Reynaldo A. Ramos Alvarez
- Anyelo Monterrey
- Carlos Daniel Hernandez Diaz
- Alejandro Martinez Gonzalez
