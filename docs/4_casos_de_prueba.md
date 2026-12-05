# 4. Casos de prueba

## Reclasificación y cola de prioridad

Datos de referencia de la guardia del 23 de noviembre de 2026. L1 llega a las 08:00 y L2 a las 08:05, ambos verdes. L3 llega a las 08:10, amarillo. L4 llega a las 08:15, amarilla embarazada. El orden inicial es **L4, L3, L1, L2**.

| Caso | Acción o dato de entrada | Resultado esperado | Comprobación |
| --- | --- | --- | --- |
| CP01–CP04 | Consultar, extraer o reclasificar en una cola vacía o con un solo elemento. | El frente y el tamaño coinciden con el contenido. Una reclasificación válida mantiene el número y la hora. | `ColaPrioridadTest`, `ServicioGuardiaTest` |
| CP05 | Reclasificar L2 a rojo a las 08:20. | Orden **L2, L4, L3, L1**. L2 conserva las 08:05 y acumula 15 minutos de espera. | `ColaPrioridadTest` |
| CP06, CP08–CP10 | Enviar el mismo nivel, un descenso, una llegada ausente, un motivo vacío o una sesión sin permiso. | Rechazo con un mensaje en español y sin escrituras. | `ColaPrioridadTest`, `ServicioGuardiaTest`, `ControladorGuardiaTest` |
| CP11–CP13 | Simular un fallo de persistencia, un conflicto y un fallo de recarga después del commit. | Se conserva la consistencia de la espera. Si hubo confirmación, se informa y se exige actualizar. | `ServicioGuardiaTest`, `LlegadaJdbcDAOTest`. PostgreSQL también comprueba el rollback por fallo de historial. |
| CP15–CP17 | Comparar un empate de nivel y hora, y pacientes con preferencia por embarazo o edad. | Se respeta la hora original, el ID resuelve empates exactos y la preferencia por edad aplica desde los 76 años. | `ColaPrioridadTest` |
| Lista enlazada | Insertar y extraer al inicio, medio y final, vaciar y consultar índices inválidos. | Se conservan el orden, los enlaces y el tamaño. Los índices inválidos se rechazan. | `LinkedListTest` |

## Acceso, atención y persistencia

| Escenario | Resultado esperado | Comprobación |
| --- | --- | --- |
| Credenciales válidas, credenciales inválidas y cierre de sesión. | La sesión tiene el rol de la cuenta activa. Una clave incorrecta o una sesión cerrada impiden operar. | `ServicioAutenticacionTest`, `ServicioGuardiaTest` |
| Registrar, reclasificar, llamar y finalizar una llegada. | PostgreSQL conserva número, historial y resultado. Una segunda espera del mismo carné se rechaza. | `PostgreSQLIntegracionTest` |
| Llamar con una atención abierta y recuperar las atenciones del médico. | El segundo llamado se rechaza. Cada médico recupera sus propias atenciones. | `PostgreSQLIntegracionTest` |
| Cierre con diagnóstico nuevo o existente y consulta de reportes. | Se reutiliza el diagnóstico si ya existe. Un cierre inválido revierte y los siete reportes pueden consultarse. | `PostgreSQLIntegracionTest` |
| Mostrar espera y reportes desde JavaFX. | El acceso funciona por rol, la tarjeta preferente muestra el icono y los reportes presentan los resultados de la fecha elegida. | Comprobación de interfaz con datos sintéticos. |

Los escenarios de la [matriz completa](analisis_is2.md#15-pruebas-documentadas-de-cu05-y-de-la-estructura) incluyen pruebas diseñadas que todavía carecen de una comprobación automatizada específica, como la carga de dos llamados simultáneos. La [evidencia de verificación](VERIFICACION_POSTGRESQL.md) recoge las ejecuciones históricas y cómo repetirlas. Desde la raíz, usar `mvn -B clean test` y definir `PG_TEST_URL` para incluir los dos métodos de integración en una base aislada.
