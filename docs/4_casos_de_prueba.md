# 4. Casos de prueba

## Reclasificación y cola de prioridad

La prueba de reclasificación usa como referencia fija la guardia del 23 de noviembre de 2026. L1 llega a las 08:00 y L2 a las 08:05, ambos verdes. L3 llega a las 08:10, amarillo. L4 llega a las 08:15, amarilla embarazada. El orden inicial es **L4, L3, L1, L2**.

| Caso | Acción o dato de entrada | Resultado esperado | Comprobación |
| --- | --- | --- | --- |
| CP01–CP04 | Consultar, extraer o reclasificar en una cola vacía o con un solo elemento. | El frente y el tamaño coinciden con el contenido. Una reclasificación válida mantiene el número y la hora. | `ColaPrioridadTest`, `ServicioGuardiaTest` |
| CP05 | Reclasificar L2 a rojo a las 08:20. | Orden **L2, L4, L3, L1**. L2 conserva las 08:05 y acumula 15 minutos de espera. | `ColaPrioridadTest` |
| CP06, CP08–CP10 | Enviar el mismo nivel, un descenso, una llegada ausente, un motivo vacío o una sesión sin permiso. | Rechazo con un mensaje en español y sin escrituras. | `ColaPrioridadTest`, `ServicioGuardiaTest`, `ControladorGuardiaTest` |
| CP11–CP13 | Simular un fallo de persistencia, un conflicto y un fallo de recarga después del commit. | Se conserva la consistencia de la espera. Si hubo confirmación, se informa y se exige actualizar. | `ServicioGuardiaTest`, `LlegadaJdbcDAOTest`. PostgreSQL también comprueba el rollback por fallo de historial. |
| CP15–CP17 | Comparar un empate de nivel y hora, y pacientes con preferencia por embarazo o edad. | Se respeta la hora original, el ID resuelve empates exactos y la preferencia por edad aplica desde los 76 años. | `ColaPrioridadTest` |
| Lista enlazada | Insertar y extraer al inicio, medio y final, vaciar y consultar índices inválidos. | Se conservan el orden, los enlaces y el tamaño. Los índices inválidos se rechazan. | `LinkedListTest` |

## Límites de alerta

| Nivel | Casos comprobados | Resultado esperado |
| --- | --- | --- |
| Amarillo | 29:59, 30:00 y 30:01 | La alerta aparece a partir del tercer caso. |
| Verde | 1:59:59, 2:00:00 y 2:00:01 | La alerta aparece a partir del tercer caso. |
| Rojo | Al llegar y tras tres horas de espera | El indicador de espera prolongada permanece oculto. |

Estas comprobaciones se ejecutan en `NivelTriajeTest`.

## Acceso, atención y persistencia

| Escenario | Resultado esperado | Comprobación |
| --- | --- | --- |
| Credenciales válidas, credenciales inválidas y cierre de sesión. | La sesión tiene el rol de la cuenta activa. Una clave incorrecta o una sesión cerrada impiden operar. | `ServicioAutenticacionTest`, `ServicioGuardiaTest` |
| Carné con letras o longitud incorrecta, nombre con números o símbolos y teléfono con formato inválido. | El registro se rechaza antes de escribir. Se admiten nombres con tildes, apóstrofos y guiones, y teléfonos con `+` inicial. Una ficha antigua puede consultarse para corregirla. | `PacienteTest`, `ServicioGuardiaTest` |
| Registrar, reclasificar, llamar y finalizar una llegada. | PostgreSQL conserva número, historial y resultado. Una segunda espera del mismo carné se rechaza. | `PostgreSQLIntegracionTest` |
| Llamar con una atención abierta y recuperar las atenciones del médico. | El segundo llamado se rechaza. Cada médico recupera sus propias atenciones. | `PostgreSQLIntegracionTest` |
| Dos médicos llaman al mismo tiempo cuando queda una sola llegada en espera. | Un médico recibe la llegada, el otro recibe cola vacía y PostgreSQL conserva una sola atención. | `PostgreSQLIntegracionTest` con conexiones independientes. |
| Cierre con diagnóstico nuevo o existente y consulta de reportes. | Se reutiliza el diagnóstico si ya existe. Un cierre inválido revierte y los siete reportes pueden consultarse. | `PostgreSQLIntegracionTest` |
| Cargar la demo a las 07:15 con una llegada exactamente a las 07:00. | La llegada de las 07:00 pertenece a la nueva guardia y las anteriores conservan su guardia de origen. | `PostgreSQLIntegracionTest` |
| Mostrar espera y reportes desde JavaFX. | El acceso funciona por rol, la tarjeta preferente muestra el icono y los reportes presentan los resultados de la fecha elegida. | Comprobación de interfaz con datos sintéticos. |

Desde la raíz, ejecutar `mvn -B clean test`. Definir `PG_TEST_URL` para incluir las cuatro pruebas de integración en una base aislada.

El 6 de diciembre de 2026 pasaron **59 pruebas** con PostgreSQL 16.4 temporal. Sin `PG_TEST_URL`, Maven omite las cuatro pruebas de integración. La comprobación de interfaz de la guía de demostración corresponde a la ejecución anterior; las nuevas validaciones se verificaron con JUnit.
