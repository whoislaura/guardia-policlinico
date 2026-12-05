# 2. Diseño de la reclasificación

La funcionalidad CU05 reubica en la espera a un paciente cuyo nivel de triaje sube. La pantalla conserva la hora original de llegada.

| Paquete Java | Responsabilidad |
| --- | --- |
| `cu.policlinico.modelo` | Paciente, llegada, estado y nivel de triaje. |
| `cu.policlinico.estructuras` | Cola de prioridad sobre la lista enlazada propia `IList`, `LinkedList` y `Node`. |
| `cu.policlinico.datos` | Contratos DAO, acceso JDBC y consultas de reportes. |
| `cu.policlinico.servicio` | Sesión, autorización, reglas de guardia y reconstrucción de la cola. |
| `cu.policlinico.interfaz` | Pantallas JavaFX y adaptador de texto `ControladorGuardia`. La pantalla invoca el servicio directamente. |

## Diagrama de clases

![Clases de diseño de la reclasificación](diagramas/2_clases.png)

## Secuencia implementada

![Secuencia de reclasificación desde JavaFX](diagramas/3_secuencia.png)

1. `GuardiaFx` recoge el carné de la tarjeta seleccionada, el nivel y el motivo. `ServicioGuardia` comprueba el rol, la sincronización y que la nueva prioridad sea mayor.
2. `LlegadaJdbcDAO` actualiza la llegada mientras siga en espera y su nivel coincida con el esperado. También inserta el historial. Confirma ambos cambios en una transacción.
3. El servicio carga las llegadas en espera en una cola nueva y sustituye su copia local cuando la carga termina. La vista consulta la cola reconstruida y anima el desplazamiento de la tarjeta.
4. Si la escritura falla, el servicio intenta recuperar la espera y avisa del error. Si PostgreSQL confirmó el cambio y después falla la recarga, el servicio señala la confirmación y exige actualizar la espera antes de seguir.

La estructura ordena por nivel, condición preferente, fecha y hora original, y número de llegada. La preferencia por embarazo o por tener más de 75 años solo decide el orden dentro del mismo nivel. [Análisis y contratos del diseño](analisis_is2.md#18-integración-de-fase-5-actualización-del-núcleo-y-del-diseño)
