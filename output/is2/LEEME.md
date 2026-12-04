# Entrega de Ingeniería de Software II

1. Abra `Guardia_IS2.eap` en Enterprise Architect. En **Ingeniería de Software II** están los casos de uso, dominio, estados, diseño de reclasificación, tablas propuestas y ocho consultas. Use **Secuencia implementada - reclasificación**; la secuencia anterior se conserva identificada como borrador. El DER original está en **ERD View**. Las tablas físicas se representan mediante clases con estereotipo `table`: los scripts SQL contienen las restricciones ejecutables.
2. Lea `analisis_is2.md`: requisitos, glosario, criterios, casos de uso y pruebas; su sección 18 describe los contratos implementados y sustituye el flujo anterior propuesto.
3. En PostgreSQL, ejecute `01_creacion.sql`, `02_datos_ejemplo.sql` y `03_consultas.sql`, en ese orden. La fecha de las consultas es un ejemplo; se parametrizará en la aplicación final.
4. El proyecto Maven está en la raíz del espacio de trabajo: `pom.xml`, `src` (clases sin paquetes) y `test` (pruebas sin paquetes). El `README.md` de la raíz explica cómo abrirlo en IntelliJ, configurar la conexión y ejecutar las pruebas.
5. `VERIFICACION_POSTGRESQL.md` describe la prueba real con PostgreSQL temporal: 41 pruebas aprobadas, incluidos scripts, autenticación, operaciones persistentes y rollback.

La interfaz Swing/JavaFX y la presentación de reportes quedan aplazadas por indicación de la usuaria; no hay un programa interactivo de escritorio todavía. La cola recupera también las llegadas pendientes de guardias anteriores: la usuaria confirmó que continúan en espera y conservan su hora de llegada original. No se han comprobado carga concurrente intensiva ni interrupciones de red durante la confirmación de una transacción.
