# Atención con prioridad en el cuerpo de guardia de un policlínico

Proyecto de curso del **Equipo 08**, ejercicio 31. Organiza la atención de pacientes que llegan sin cita, mantiene una cola de espera por prioridad y deja constancia de cada llegada, reclasificación y atención en PostgreSQL. Los datos registrados permiten consultar estadísticas de la guardia.

## Funcionamiento

1. La enfermera de triaje inicia sesión, registra al paciente y su llegada e indica el motivo de consulta, el nivel y si es una paciente embarazada. La llegada entra en estado **En espera**.
2. La cola ordena por nivel (**rojo → amarillo → verde**). Dentro del mismo nivel, tienen preferencia las embarazadas y las personas mayores de 75 años cumplidos al llegar. Si la preferencia es la misma, se atiende primero a quien llegó antes. El número de llegada resuelve empates exactos de fecha y hora.
3. Mientras una llegada está en espera, la enfermera puede reclasificarla a un nivel de mayor prioridad. Se registra el motivo y se mantiene la fecha y la hora originales.
4. El médico llama al siguiente paciente cuando no tiene atenciones abiertas. Dentro de la misma transacción, PostgreSQL comprueba esa condición, selecciona la llegada de mayor prioridad, guarda el inicio y cambia el estado a **En atención**.
5. El médico finaliza la atención con diagnóstico, tratamiento y destino. Los destinos son alta, remisión al hospital e ingreso en observación. La remisión exige un diagnóstico presuntivo. La llegada pasa a **Atendido**.
6. La sala muestra alertas para pacientes amarillos con **más de 30 minutos** de espera y verdes con **más de 2 horas**. El cálculo usa la hora original de llegada. Dirección puede consultar siete reportes en tablas por guardia.

Una persona puede tener una sola llegada **En espera**. Puede registrar una nueva si la anterior está **En atención**. Cada guardia empieza a las **07:00** y termina a las **07:00** del día siguiente. Una llegada exactamente a las 07:00 se asigna a la nueva guardia. Los pendientes siguen en la cola y conservan su hora y guardia de origen.

El servicio recupera la espera al iniciar y reconstruye la cola desde PostgreSQL después de confirmar los cambios. Si un cambio se guarda pero falla la recarga de la espera, el controlador informa que la operación se confirmó y el servicio exige actualizar la cola antes de continuar.

## Especificaciones y alcance

- Java **17 o superior** y Maven **3**. El código está en `src/main/java/cu/policlinico/`, agrupado en `modelo`, `estructuras`, `datos`, `servicio` e `interfaz`. Las pruebas están en `src/test/java/`.
- PostgreSQL con JDBC **42.7.5** y consultas parametrizadas. El esquema protege la integridad con claves, restricciones, disparadores y un índice único para impedir dos llegadas en espera del mismo paciente.
- JUnit **5.10.2** para pruebas de la estructura de datos, el controlador, el servicio, la autenticación y la persistencia. La integración se verificó con PostgreSQL **16.4**.
- Cola de prioridad implementada con una lista simplemente enlazada propia, basada en el material de clase `LinkedList.pdf`. Utiliza `IList<E>`, `LinkedList<E>` y `Node<E>` sin colecciones de Java para representar la espera. Insertar, buscar y reclasificar cuesta O(n). Consultar o extraer el frente y consultar el tamaño cuesta O(1).
- Autenticación mediante PBKDF2 con HMAC-SHA-256 y sal aleatoria. Enfermería registra y reclasifica, medicina llama y finaliza atenciones y dirección consulta reportes.
- JavaFX **17.0.6** con vistas FXML, sin CSS propio ni hilos creados por la aplicación. La sala muestra colores, símbolos de preferencia, tiempos y desplazamiento al reclasificar. Los tiempos se actualizan localmente y el botón **Actualizar** recupera los cambios de otros puestos.
- Las consultas JDBC son secuenciales y tienen tiempos límite. La ventana puede quedar ocupada mientras responde PostgreSQL.

## Clases del proyecto

| Clase o tipo | Responsabilidad |
| --- | --- |
| [`Paciente`](src/main/java/cu/policlinico/modelo/Paciente.java) | Representa al paciente, valida su carné de 11 dígitos y calcula la edad en una fecha. |
| [`Llegada`](src/main/java/cu/policlinico/modelo/Llegada.java) | Registro inmutable de la llegada. Calcula la preferencia y valida y aplica la reclasificación. |
| [`NivelTriaje`](src/main/java/cu/policlinico/modelo/NivelTriaje.java) | Define rojo, amarillo y verde y su orden de prioridad. |
| [`EstadoLlegada`](src/main/java/cu/policlinico/modelo/EstadoLlegada.java) | Define los estados en espera, en atención y atendido. |
| [`IList<E>`](src/main/java/cu/policlinico/estructuras/IList.java) | Declara las operaciones de añadir, eliminar, consultar, medir y vaciar una lista. |
| [`Node<E>`](src/main/java/cu/policlinico/estructuras/Node.java) | Guarda un elemento y la referencia al nodo siguiente. |
| [`LinkedList<E>`](src/main/java/cu/policlinico/estructuras/LinkedList.java) | Implementa la lista simplemente enlazada con un primer nodo y un contador de elementos. |
| [`ColaPrioridad`](src/main/java/cu/policlinico/estructuras/ColaPrioridad.java) | Mantiene las llegadas ordenadas en una lista propia. Controla duplicados, búsqueda, extracción y reclasificación. |
| [`LlegadaDAO`](src/main/java/cu/policlinico/datos/LlegadaDAO.java) | Define el contrato para cargar la espera y persistir las operaciones de guardia. |
| [`LlegadaJdbcDAO`](src/main/java/cu/policlinico/datos/LlegadaJdbcDAO.java) | Implementa el contrato con PostgreSQL y coordina las escrituras e historial en transacciones. |
| [`UsuarioCuenta`](src/main/java/cu/policlinico/datos/UsuarioCuenta.java) | Datos persistidos de una cuenta, incluido el hash, el rol y el código de médico cuando corresponde. |
| [`UsuarioDAO`](src/main/java/cu/policlinico/datos/UsuarioDAO.java) | Define la búsqueda de una cuenta activa por nombre de usuario. |
| [`UsuarioJdbcDAO`](src/main/java/cu/policlinico/datos/UsuarioJdbcDAO.java) | Busca en PostgreSQL las cuentas activas mediante JDBC. |
| [`ServicioAutenticacion`](src/main/java/cu/policlinico/servicio/ServicioAutenticacion.java) | Genera y verifica hashes de contraseña y abre sesiones para cuentas válidas. |
| [`Sesion`](src/main/java/cu/policlinico/servicio/Sesion.java) | Representa una sesión activa, comprueba el rol autorizado y permite cerrar el acceso. |
| [`ServicioGuardia`](src/main/java/cu/policlinico/servicio/ServicioGuardia.java) | Aplica los permisos y las reglas de negocio, coordina la persistencia y recupera la cola. |
| [`GuardiaFx`](src/main/java/cu/policlinico/interfaz/GuardiaFx.java) | Abre las vistas FXML y conecta los controles, la navegación y la animación con los servicios. |
| [`ReporteGuardia`](src/main/java/cu/policlinico/datos/ReporteGuardia.java) | Define los siete reportes de dirección con sus columnas y consultas JDBC parametrizadas. |
| [`ControladorGuardia`](src/main/java/cu/policlinico/interfaz/ControladorGuardia.java) | Recibe entradas de texto, invoca el servicio y devuelve mensajes de resultado o error en español. |
| [`OperacionConfirmadaException`](src/main/java/cu/policlinico/servicio/OperacionConfirmadaException.java) | Distingue una operación guardada cuyo resultado no pudo recargarse en la cola local. |

## Ejecutar la aplicación JavaFX

Necesitas un JDK 17 o superior, Maven, un servidor PostgreSQL y el cliente `psql` disponible en la terminal. Ejecuta los comandos desde la raíz del repositorio en la misma sesión de PowerShell.

### Crear la base de demostración

Ajusta el servidor, el puerto y el usuario de PostgreSQL. Usa un usuario con permiso para crear la base. Carga [el esquema](db/01_creacion.sql) y [los datos de ejemplo](db/02_datos_ejemplo.sql).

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

### Crear las cuentas de aplicación

Elige una clave para cada cuenta cuando PowerShell la solicite. La entrada se mantiene oculta. JShell genera los hashes con el mismo método que usa la aplicación y `psql` guarda los hashes.

| Cuenta | Rol | Acceso principal |
| --- | --- | --- |
| `demo_enfermeria` | `ENFERMERA` | Sala de espera y registro de llegadas. |
| `demo_medico` | `MEDICO`, vinculado a `M01` | Llamado y cierre de atenciones. |
| `demo_direccion` | `DIRECTOR` | Reportes de guardia. |

```powershell
mvn -B compile
if ($LASTEXITCODE -ne 0) { throw 'No se pudo compilar el proyecto.' }

$generarHash = @'
import cu.policlinico.servicio.ServicioAutenticacion;
System.out.println(ServicioAutenticacion.generarHash(System.getenv("POLICLINICO_DEMO_CLAVE").toCharArray()));
/exit
'@

$hashesDemo = @{}
foreach ($nombre in 'demo_enfermeria', 'demo_medico', 'demo_direccion') {
    $clave = Read-Host "Elige la clave para $nombre" -AsSecureString
    try {
        if ($clave.Length -eq 0) { throw "La clave de $nombre está vacía." }
        $env:POLICLINICO_DEMO_CLAVE = [System.Net.NetworkCredential]::new('', $clave).Password
        $salida = $generarHash | jshell --class-path target/classes -
        $hash = @($salida | Where-Object { $_ -match '^pbkdf2\$210000\$[A-Za-z0-9+/=]+\$[A-Za-z0-9+/=]+$' })
        if ($LASTEXITCODE -ne 0 -or $hash.Count -ne 1) { throw "No se pudo generar el hash de $nombre." }
        $hashesDemo[$nombre] = $hash[0]
    } finally {
        Remove-Item Env:POLICLINICO_DEMO_CLAVE -ErrorAction SilentlyContinue
        $clave.Dispose()
    }
}

@"
INSERT INTO usuario (nombre_usuario, hash_contrasena, rol, codigo_medico) VALUES
    ('demo_enfermeria', '$($hashesDemo['demo_enfermeria'])', 'ENFERMERA', NULL),
    ('demo_medico', '$($hashesDemo['demo_medico'])', 'MEDICO', 'M01'),
    ('demo_direccion', '$($hashesDemo['demo_direccion'])', 'DIRECTOR', NULL);
"@ | psql -X @pgConexion -d policlinico_demo -v ON_ERROR_STOP=1
if ($LASTEXITCODE -ne 0) { throw 'No se pudieron crear las cuentas de demostración.' }
```

### Abrir la aplicación y hacer el recorrido

En el cuadro de credenciales introduce la cuenta del servidor PostgreSQL. En la ventana JavaFX usa las cuentas de aplicación que acabas de crear.

```powershell
$env:PG_URL = "jdbc:postgresql://$($pgServidor):$pgPuerto/policlinico_demo"
$credencial = Get-Credential -UserName $pgUsuario -Message 'Cuenta de PostgreSQL para la aplicación'
$env:PG_USUARIO = $credencial.UserName
$env:PG_CLAVE = $credencial.GetNetworkCredential().Password
try { mvn javafx:run } finally { Remove-Item Env:PG_CLAVE }
```

1. Inicia sesión como enfermería. En **Espera** verás cuatro llegadas. La roja encabeza la cola y la embarazada aparece antes que el otro paciente amarillo. Para probar el movimiento, selecciona la llegada #1 y reclasifícala de verde a amarillo.
2. Cierra sesión y entra como médico. Llama al siguiente paciente y registra diagnóstico, tratamiento y destino para cerrar su atención.
3. Cierra sesión y entra como dirección. En **Reportes**, elige el **23/11/2026** para consultar las llegadas por nivel y las atenciones por diagnóstico o destino de esa guardia.

## Uso del núcleo desde Java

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

El ejemplo usa `PGSimpleDataSource` de `org.postgresql.ds`, `Clock` y `ZoneId` de `java.time`, `LlegadaJdbcDAO` y `UsuarioJdbcDAO` de `cu.policlinico.datos`, `ServicioAutenticacion`, `ServicioGuardia` y `Sesion` de `cu.policlinico.servicio`, y `ControladorGuardia` de `cu.policlinico.interfaz`. Para los reportes, ejecuta [las ocho consultas SQL](db/03_consultas.sql). Las consultas por guardia traen una fecha de ejemplo que puedes sustituir por el inicio del turno que quieras consultar.

## Documentación

1. [Casos de uso](docs/1_casos_de_uso.md)
2. [Diseño de la reclasificación](docs/2_diseno.md)
3. [Diseño de la base de datos](docs/3_base_de_datos.md)
4. [Casos de prueba](docs/4_casos_de_prueba.md)
5. [Proyecto de Enterprise Architect](docs/5_enterprise_architect.md)

Los [diagramas en PNG](docs/diagramas/) se exportan desde el [modelo editable](ea/Guardia_IS2.eap).

## Pruebas

Desde la raíz, ejecuta:

```powershell
mvn test
```

Las pruebas unitarias cubren lista y cola vacías, un elemento, inserción, extracción, prioridad, reclasificación, validaciones, permisos y errores de persistencia. Para ejecutar las tres pruebas de `PostgreSQLIntegracionTest`, define `PG_TEST_URL` con una URL JDBC hacia una base de prueba cuya cuenta pueda crear esquemas. La prueba crea y elimina su propio esquema y usa datos sintéticos. Maven deja los resultados en `target/surefire-reports/`.

[Escenarios y resultados de verificación](docs/4_casos_de_prueba.md).

## Equipo

**Equipo 08** · Ingeniería Informática

- Laura García Miguel
- Reynaldo A. Ramos Alvarez
- Anyelo Monterrey
- Carlos Daniel Hernandez Diaz
- Alejandro Martinez Gonzalez
