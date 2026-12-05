# 1. Modelado de casos de uso

El sistema del Equipo 08 organiza la atención de pacientes sin cita en el cuerpo de guardia. La enfermera de triaje registra y reclasifica llegadas, el médico llama y atiende, y el director consulta los resultados de la guardia. Los tres roles se autentican y pueden cerrar su sesión.

![Casos de uso del cuerpo de guardia](diagramas/1_casos_de_uso.png)

| ID | Caso de uso | Actor o condición |
| --- | --- | --- |
| CU01 | Iniciar sesión | Usuario del sistema con una cuenta activa. |
| CU02 | Cerrar sesión | Usuario del sistema con sesión activa. |
| CU03 | Registrar llegada | Enfermera de triaje. |
| CU04 | Registrar paciente | Extiende CU03 cuando el carné todavía no figura en el sistema. |
| CU05 | Reclasificar llegada | Enfermera de triaje. |
| CU06 | Consultar sala de espera | Enfermera de triaje o médico de guardia. |
| CU07 | Mostrar alerta de espera | Extiende CU06 si un amarillo supera los 30 minutos o un verde supera las 2 horas. |
| CU08 | Llamar al siguiente paciente | Médico de guardia sin una atención abierta. |
| CU09 | Finalizar atención | Médico responsable de la atención abierta. |
| CU10 | Consultar estadísticas de guardia | Director del policlínico. |

## CU05 · Reclasificar una llegada

La enfermera inicia sesión y consulta la espera sincronizada. La llegada debe seguir en espera.

1. La enfermera selecciona una tarjeta, escoge un nivel de mayor prioridad y escribe el motivo.
2. El servicio comprueba el permiso, valida la solicitud y busca la llegada por carné.
3. PostgreSQL actualiza el nivel y guarda el historial en una transacción.
4. El servicio reconstruye la cola con las llegadas que siguen en espera. La llegada conserva su número, la hora original y su condición preferente.
5. La sala muestra la nueva posición y conserva el tiempo transcurrido desde la llegada.

| Alternativa | Respuesta del sistema |
| --- | --- |
| Campos incompletos, sesión cerrada o rol incorrecto | Informa el motivo del rechazo. |
| Llegada ausente, nivel igual o inferior, o nivel actual rojo | Rechaza la solicitud antes de escribir en la base de datos. |
| Cambio simultáneo antes de confirmar | Informa el conflicto e intenta recuperar la espera persistida. |
| Falla la escritura del historial | Revierte la transacción y muestra el error. |
| La escritura se confirma y falla la recarga | Informa que el cambio quedó guardado y pide actualizar la espera antes de continuar. |

Las descripciones ampliadas de los demás casos están en el [análisis del proyecto](analisis_is2.md#9-modelo-de-casos-de-uso).
