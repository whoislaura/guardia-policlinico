# 3. Diseño de la base de datos

PostgreSQL conserva las llegadas, sus reclasificaciones, las atenciones y las cuentas. El servicio recupera la cola leyendo las llegadas en estado `EN_ESPERA`.

1. [01_creacion.sql](../db/01_creacion.sql) crea las tablas, los catálogos, las restricciones y los índices.
2. [02_datos_ejemplo.sql](../db/02_datos_ejemplo.sql) carga cuatro llegadas en espera y dos atenciones finalizadas respecto a la hora de La Habana, y crea las tres cuentas demo con sus hashes. Asigna las llegadas a su guardia y muestra los totales por fecha al terminar. La tabla `espera_demo` identifica las llegadas precargadas y su espera visual inicial al abrir JavaFX. La fecha registrada se usa para la prioridad y los reportes. Los accesos se describen en el [README](../README.md#cuentas-de-demostración).
3. [03_consultas.sql](../db/03_consultas.sql) contiene ocho consultas de estadísticas y de alertas. Los reportes usan la guardia más reciente con atenciones finalizadas o, si todavía no hay, la más reciente con llegadas. Las alertas revisan la espera de todas las guardias con la hora de La Habana. En JavaFX, el usuario puede elegir la fecha para los siete reportes.

## Diagrama entidad-relación

![Modelo conceptual del cuerpo de guardia](diagramas/4_entidad_relacion.png)

Cada paciente puede tener varias llegadas. Cada llegada pertenece a una guardia, puede registrar varias reclasificaciones y puede dar lugar a una atención. Cada atención pertenece a un médico. Una cuenta de rol médico está vinculada a un único médico y ese vínculo es exclusivo.

## Modelo relacional en tercera forma normal

| Tabla | Clave primaria | Claves foráneas |
| --- | --- | --- |
| `paciente` | `ci` | — |
| `medico` | `codigo` | — |
| `guardia` | `inicio` | — |
| `usuario` | `id_usuario` | `codigo_medico → medico`, opcional y único |
| `nivel_triaje` | `codigo` | — |
| `estado_llegada` | `codigo` | — |
| `diagnostico` | `id_diagnostico` | — |
| `destino_paciente` | `codigo` | — |
| `llegada` | `id_llegada` | `ci → paciente`, `nivel_triaje → nivel_triaje`, `estado → estado_llegada`, `inicio_guardia → guardia` |
| `reclasificacion` | `id_reclasificacion` | `id_llegada → llegada`, `nivel_anterior → nivel_triaje`, `nivel_nuevo → nivel_triaje` |
| `atencion` | `id_atencion` | `id_llegada → llegada` único, `codigo_medico → medico`, `id_diagnostico → diagnostico`, `destino → destino_paciente` |

Los atributos son atómicos y las claves primarias son simples. Los datos del paciente y del médico se consultan por sus claves foráneas. Los catálogos conservan las descripciones de nivel, estado, diagnóstico y destino. La edad, la espera y la posición en la cola se calculan a partir de los datos registrados. El fin de guardia se materializa y un `CHECK` garantiza que sea exactamente un día después del inicio.

## Modelo físico y restricciones

![Modelo físico de las 11 tablas de PostgreSQL](diagramas/5_modelo_fisico.png)

- Cada guardia comienza a las 07:00. La hora de llegada debe pertenecer a esa guardia. Los pacientes pendientes conservan su guardia de origen.
- Un índice único parcial admite como máximo una llegada en espera por paciente. Una llegada en atención permite registrar otra en espera.
- Las claves foráneas validan las referencias. Los `CHECK` comprueban los valores de cada fila, incluido el cierre con diagnóstico, tratamiento y destino. La remisión exige diagnóstico presuntivo. Java valida que solo se pueda subir la prioridad en espera y guarda juntos los cambios de estado de la llegada y su atención. Las escrituras directas en SQL quedan sujetas a las restricciones del esquema y pueden omitir las reglas de Java.
- JDBC usa transacciones y un bloqueo común al registrar, reclasificar, llamar y cerrar. Antes de llamar, comprueba que el médico no tenga una atención abierta y selecciona la llegada con mayor prioridad dentro de la transacción.
