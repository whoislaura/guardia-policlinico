# 1. Modelado de casos de uso

El sistema del Equipo 08 organiza la atención de pacientes sin cita en el cuerpo de guardia. La enfermera de triaje registra y reclasifica llegadas, el médico llama y atiende, y el director consulta los resultados de la guardia. Los tres roles se autentican y pueden cerrar su sesión.

## Diagrama de casos de uso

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

## Requisitos funcionales

| ID | Requisito | Caso de uso |
| --- | --- | --- |
| RF01 | Autenticar una cuenta activa y habilitar las acciones de su rol. | CU01 |
| RF02 | Cerrar la sesión y regresar a la pantalla de acceso. | CU02 |
| RF03 | Buscar al paciente por carné y registrar su ficha si es nuevo. | CU03, CU04 |
| RF04 | Numerar y registrar la llegada en la guardia correspondiente. Incorporarla a la espera según su prioridad y rechazar una segunda llegada en espera del mismo paciente. | CU03 |
| RF05 | Subir el nivel de una llegada en espera, guardar el historial y desplazar visualmente el nodo conservando su hora original. | CU05 |
| RF06 | Mostrar la espera agrupada por nivel, con color, número de llegada, paciente, tiempo y símbolos de preferencia. | CU06 |
| RF07 | Avisar cuando una llegada amarilla supera 30 minutos o una verde supera dos horas. | CU06, CU07 |
| RF08 | Llamar al paciente de mayor prioridad, guardar el inicio de la atención y asignarla al médico de la sesión. | CU08 |
| RF09 | Cerrar una atención con diagnóstico, tratamiento y destino. Exigir diagnóstico presuntivo cuando el destino sea remisión. | CU09 |
| RF10 | Consultar reportes por guardia, entre ellos llegadas por triaje y atenciones finalizadas por diagnóstico y destino. | CU10 |
| RF11 | Recuperar la espera al iniciar o actualizar, incluidas las llegadas pendientes de guardias anteriores. | CU01, CU06 |
| RF12 | Conservar en PostgreSQL pacientes, llegadas, historial de triaje, médicos, atenciones, guardias y cuentas de aplicación. | Transversal |

## Requisitos no funcionales

| ID | Criterio |
| --- | --- |
| RNF01 | Aplicación de escritorio en Java 17 o superior con JavaFX y textos en español. |
| RNF02 | Separación por paquetes de modelo, estructuras, datos, servicio e interfaz. |
| RNF03 | Cola de prioridad sobre una lista enlazada propia, con nodos y referencias. |
| RNF04 | Acceso a PostgreSQL mediante DAO JDBC, consultas parametrizadas y transacciones para los cambios que abarcan varias escrituras. |
| RNF05 | Validación de las entradas y mensajes comprensibles que indiquen cómo corregir el problema. |
| RNF06 | Almacenamiento de contraseñas mediante PBKDF2 con HMAC-SHA-256 y sal aleatoria por cuenta. |
| RNF07 | Autorización por rol y sesión activa en las operaciones protegidas. |
| RNF08 | Recuperación del mismo orden de espera al reabrir la aplicación. Aviso diferenciado cuando una escritura se confirma y la recarga falla. |
| RNF09 | Niveles identificables por color y texto, con símbolos de preferencia, formularios etiquetados y controles utilizables por teclado. |
| RNF10 | Selección del paciente e inicio de su atención en una sola transacción, de modo que dos médicos no puedan recibir la misma llegada. |
| RNF11 | Inserción y reclasificación locales O(n). Consulta y extracción del frente y consulta del tamaño O(1). |
| RNF12 | Horas de llegada y espera calculadas con la hora local de La Habana. Cada guardia abarca desde las 07:00 hasta antes de las 07:00 del día siguiente. |

## CU03 · Registrar una llegada

La enfermera tiene una sesión activa y la espera está sincronizada. El caso comienza cuando una persona llega al cuerpo de guardia.

1. La enfermera introduce el carné y busca al paciente. Si existe, el sistema precarga su ficha. Si es nuevo, solicita sus datos mediante CU04.
2. La enfermera indica el motivo de consulta, selecciona el nivel de triaje y marca el embarazo si corresponde.
3. El servicio valida los datos. PostgreSQL asigna un número a la llegada y registra la hora, la guardia y el estado **En espera**. Si la ficha es nueva, se guarda dentro de la misma transacción.
4. El servicio recarga la espera y la ordena por nivel, condición preferente, hora de llegada e identificador. El formulario muestra el número del nuevo registro y la sala refleja su posición al volver a ella.

| Alternativa | Respuesta del sistema |
| --- | --- |
| Carné, datos personales, motivo o nivel inválidos | Indica el campo que requiere corrección. |
| El paciente ya tiene una llegada en espera | Rechaza la segunda llegada. Si la llegada previa está en atención, puede registrarse una nueva. |
| Falla la escritura | Informa el error e intenta recuperar la espera desde PostgreSQL. |
| La escritura se confirma y falla la recarga | Indica que la llegada quedó guardada y pide actualizar antes de repetir la operación. |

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

## CU06 · Consultar la sala de espera

La enfermera o el médico tiene una sesión activa y abre **Espera**.

1. La aplicación consulta la cola y muestra las llegadas agrupadas en rojo, amarillo y verde. Dentro de cada grupo conserva el orden de prioridad.
2. Cada tarjeta muestra el número, el paciente, el nivel, el tiempo de espera y los símbolos de preferencia que correspondan.
3. Mientras la vista está abierta, el sistema actualiza los tiempos. CU07 muestra una alerta al superar 30 minutos para amarillo o dos horas para verde.
4. Para ver los cambios hechos desde otro puesto, el usuario pulsa **Actualizar** y la aplicación reconstruye la cola desde PostgreSQL.

Si un nivel está vacío, la sala muestra **Sin llegadas** en ese grupo. Si la recarga falla, informa el problema y bloquea el llamado o la reclasificación hasta recuperar la espera.

## CU08 · Llamar al siguiente paciente

El médico tiene una sesión activa vinculada a su registro profesional. Solicita el siguiente paciente desde la sala de espera o desde atención.

1. PostgreSQL comprueba dentro de la transacción que el médico no tenga una atención abierta.
2. Selecciona la llegada de mayor prioridad entre las que siguen en espera, registra el médico y la hora de inicio y cambia el estado a **En atención**.
3. Una vez confirmado el cambio, el servicio reconstruye la cola sin la llegada llamada. JavaFX abre la vista de atención con la llegada asignada.

Si el médico tiene una atención abierta, el sistema rechaza un llamado adicional. Si la cola está vacía, avisa que no hay pacientes pendientes. Ante un fallo de escritura, informa el error e intenta recuperar la espera. Si la escritura se confirma y la recarga falla, informa que el llamado quedó registrado y pide actualizar antes de continuar.

## CU09 · Finalizar una atención

El médico tiene una atención abierta a su nombre y selecciona la consulta que va a cerrar.

1. Elige un diagnóstico del catálogo o escribe uno nuevo, indica el tratamiento y selecciona alta, remisión al hospital o ingreso en observación.
2. Si el destino es remisión, introduce el diagnóstico presuntivo.
3. Al confirmar, se validan los datos. PostgreSQL guarda el resultado y la hora de fin y cambia la llegada a **Atendido** dentro de la misma transacción.
4. La pantalla confirma el cierre y vuelve a consultar las atenciones abiertas del médico.

Si falta un dato o la atención dejó de estar disponible, la aplicación informa el problema. Si los cambios se confirman y falla la recarga de la espera, avisa que el cierre quedó guardado y pide actualizar antes de repetirlo.

## CU10 · Consultar estadísticas de guardia

El director inicia sesión y abre **Reportes**.

1. Elige la fecha de inicio de la guardia y el reporte. El intervalo comienza a las 07:00 y termina justo antes de las 07:00 del día siguiente.
2. El servicio comprueba el rol y solicita el reporte a PostgreSQL para esa guardia de origen.
3. La pantalla muestra el período y la tabla de resultados. Puede consultar llegadas por triaje y estado, atenciones finalizadas por diagnóstico y destino, tiempos de espera y cruces por nivel.

Cuando una consulta no tiene filas, se muestran las cantidades cero que devuelve la consulta o el mensaje **Sin datos para esta guardia**. Si falla la conexión, la pantalla informa que no pudo consultar el reporte.
