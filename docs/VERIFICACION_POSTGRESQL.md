# Verificación de persistencia

Se ejecutó la suite completa con PostgreSQL **16.4 real**, sin instalación del servidor en Windows. Resultado: **41 pruebas, 0 fallos, 0 errores, 0 omitidas; BUILD SUCCESS**.

El servidor temporal se extrajo en `tmp/pg-temporal`, se inicializó con `initdb`, escuchó solo en `127.0.0.1:55439` y se detuvo al terminar. No se modificó ninguna base de datos del usuario. El bundle Windows procede de [zonkyio/embedded-postgres-binaries](https://github.com/zonkyio/embedded-postgres-binaries), descargado de Maven Central, versión 16.4.0.

La prueba `PostgreSQLIntegracionTest` crea un esquema propio, carga [01_creacion.sql](../db/01_creacion.sql), [02_datos_ejemplo.sql](../db/02_datos_ejemplo.sql) y [03_consultas.sql](../db/03_consultas.sql), y elimina el esquema al finalizar. Verifica registro con número generado, cuatro pacientes del ejemplo, selección por prioridad, nueva llegada durante atención, rechazo de segunda espera, reclasificación, cierre, autenticación PBKDF2 y ejecución controlador-servicio-JDBC. Un trigger de prueba provoca un fallo al insertar el historial para comprobar que la actualización de triaje se revierte.

Para repetir con una instancia de prueba accesible, establecer `PG_TEST_URL` como URL JDBC y ejecutar `mvn test` desde la raíz del proyecto, donde está `pom.xml`. Ejemplo local: `jdbc:postgresql://127.0.0.1:55439/postgres?user=postgres`. La cuenta debe poder crear y borrar su esquema temporal. Sin esta variable, solo la prueba de integración se omite; el resto se ejecuta. Los resultados están en `target/surefire-reports` (la evidencia anterior se conserva en `output/is2/prototipo-cola/target/surefire-reports`).

El esquema usa claves foráneas, CHECK, índice único parcial para una espera por paciente, restricciones de prioridad y triggers diferidos de coherencia entre llegada y atención. Registro, llamada, reclasificación y cierre toman el mismo bloqueo transaccional de PostgreSQL antes de modificar la cola persistida. No se han simulado cargas de muchos puestos simultáneos ni fallos de red durante el instante de confirmación.


Después de adaptar la estructura a LinkedList.pdf se repitió `mvn -B clean test` con PostgreSQL temporal: **47 pruebas, 0 fallos, 0 errores, 0 omitidas**. Incluye seis nuevas pruebas de IList/LinkedList/Node (vacío, uno, inserción/extracción, índices inválidos, clear y enlaces), además de las 41 anteriores. El servidor temporal se detuvo al finalizar.

## Integración con JavaFX

El 4 de diciembre de 2026 se ejecutó `mvn -o -B clean test` con PostgreSQL 16.4 temporal. Las **48 pruebas** pasaron, incluidas dos de integración. Se comprobó el rechazo de un segundo llamado con atención abierta, la recuperación de las atenciones propias, la creación y reutilización del diagnóstico, la reversión si el cierre falla, los permisos y las siete consultas por guardia.

Una comprobación adicional abrió JavaFX contra un esquema aislado con cuentas sintéticas. Recorrió el acceso rechazado y válido, la precarga y el registro, la reclasificación, el llamado, la confirmación de descarte al cambiar de una atención antigua a otra, el cierre con diagnóstico nuevo y la consulta de los siete reportes. El esquema se eliminó y PostgreSQL temporal se detuvo.


## Verificación de la estructura Maven

El 5 de diciembre de 2026 se ejecutó `mvn -B clean test` desde la raíz con PostgreSQL 16.4 temporal, en un clúster aislado en `127.0.0.1:55449`. Pasaron las **48 pruebas**, incluidas las dos de integración, sin fallos, errores u omisiones. La ejecución sin `PG_TEST_URL` aprobó 46 pruebas y omitió las dos de integración.

`mvn javafx:run` abrió la ventana de acceso desde `cu.policlinico.interfaz.GuardiaFx`. Con un esquema de prueba se verificaron el acceso, la sala de espera y su icono de embarazo, el registro, la reclasificación, el llamado, el cierre de atención y los siete reportes.
