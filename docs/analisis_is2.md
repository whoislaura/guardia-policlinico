# Ingeniería de Software II: cuerpo de guardia del policlínico

Fecha: 23 de noviembre de 2026. Propuesta de análisis y diseño para modelar en Enterprise Architect (EA), dentro de RUP.

## 1. Fuentes, alcance y estado real

1. **Orden del proyecto**: `Equipo_08_Atencion_con_prioridad_en_el_cuerpo_de_guardia_de_un_policli.md` y su PDF. Fuente de requisitos del negocio y de restricciones técnicas.
2. **Orientaciones PC_IS2.pdf**, página 1: exige casos de uso; diseño de una funcionalidad relevante mediante clases y secuencia con las cuatro capas, validación y errores; DER y modelo físico PostgreSQL, consultas, creación y datos; casos de prueba y JUnit para estructura vacía y de un elemento.
3. **Aclaraciones del usuario**: guardias de 24 horas, de las 07:00 a las 07:00 del día siguiente; se permite registrar una nueva llegada mientras otra del paciente está en atención; hay usuarios y autenticación; quienes continúan en espera al cambiar la guardia conservan su hora original.
4. **MER(2).pgerd**: modelo de pgAdmin con nueve tablas y catálogos. Se adopta como base de nombres y tipos.
5. **DER2 (2).EAP**: modelo previo de EA, a complementar en una copia. La existencia de un elemento previo no lo convierte en requisito.
6. **Imagen adjunta**: borrador de cuatro tablas. Difiere del pgerd: CI varchar(20) frente a char(11), código médico integer frente a varchar(10), diagnóstico libre frente a catálogo, PK de atención distinta. No se deben mezclar las variantes sin declarar la decisión.

La entrega incluye análisis, diseño, pruebas y una interfaz de escritorio JavaFX conectada a PostgreSQL. Las secciones 17 y 18 conservan el historial del núcleo; la integración gráfica se describe al final.

No se añaden citas, facturación, farmacia, historia clínica completa, gestión de camas, registro público de cuentas ni administración gráfica de usuarios. Las cuentas iniciales se suministrarán por configuración/datos de instalación.

## 2. Extracción: actores

| ID | Actor | Objetivo / participación |
|---|---|---|
| A01 | Usuario del sistema (abstracto) | Autenticarse y cerrar su sesión. Generaliza los tres roles operativos. |
| A02 | Enfermera de triaje | Registrar paciente y llegada; asignar nivel; reclasificar; consultar la espera y sus alertas. |
| A03 | Médico de guardia | Llamar al siguiente paciente, iniciar y finalizar su atención; consultar espera. Su cuenta se vincula con el registro profesional del médico. |
| A04 | Director del policlínico | Consultar estadísticas de la guardia por triaje, diagnóstico y destino. |

Paciente, Guardia, PostgreSQL y la cola no son actores humanos del sistema. El paciente es una entidad atendida: el enunciado no le asigna acceso directo. PostgreSQL es infraestructura interna. El reloj se modela como servicio de tiempo, no como un usuario.

## 3. Datos y glosario

| Término | Definición y datos mínimos |
|---|---|
| Paciente | Persona identificada por CI; nombre, nacimiento, sexo, dirección, teléfono. En el diseño físico base CI usa char(11); es una decisión heredada del pgerd, no una longitud impuesta por la orden. |
| Llegada | Visita numerada del paciente, distinta de su registro personal: instante de llegada, motivo, triaje actual, embarazo en esa visita, estado y guardia de origen. |
| Guardia | Intervalo local semiabierto [día D 07:00, día D+1 07:00). Identificada por su inicio. No es un simple día del calendario. |
| Nivel de triaje | ROJO (orden 1, inmediato), AMARILLO (orden 2, urgente), VERDE (orden 3, puede esperar). Menor orden numérico significa mayor prioridad. |
| Condición preferente | Embarazada o edad cumplida al llegar mayor de 75 años. Ambas condiciones forman una sola preferencia; cumplir ambas no concede una prioridad adicional. |
| Prioridad | Orden lexicográfico: nivel, preferencia, instante original de llegada y número de llegada como desempate técnico estable. |
| Espera | Conjunto ordenado de llegadas con estado EN_ESPERA. No incluye pacientes EN_ATENCION ni ATENDIDO. |
| Cola de prioridad | Lista enlazada propia con nodos ordenados; inserta según prioridad y extrae por el frente. No usa colecciones java.util para representarla. |
| Reclasificación | Aumento estricto de la prioridad clínica de una llegada EN_ESPERA: VERDE a AMARILLO o ROJO; AMARILLO a ROJO. Conserva fecha/hora original. |
| Alerta de espera | Aviso por espera estrictamente mayor de 30 minutos en AMARILLO o mayor de 120 en VERDE. No altera automáticamente el nivel. |
| Atención | Relación entre una llegada y un médico; inicio al llamarla y fin al completar la consulta, diagnóstico, tratamiento y destino. |
| Destino | ALTA, REMISION u OBSERVACION. En REMISION se exige diagnóstico presuntivo no vacío. |
| Diagnóstico | Resultado clínico registrado en catálogo para agrupar estadísticas de forma consistente. No equivale al motivo de consulta. |
| Usuario | Cuenta con nombre de acceso único, hash de contraseña, rol y condición de activa. No equivale al paciente ni al registro de médico. |
| Sesión | Identidad autenticada y rol utilizados para autorizar operaciones. Cerrar sesión impide seguir operando con esa identidad. |
| Persistencia | Almacenamiento en PostgreSQL mediante JDBC en un paquete independiente. Es la fuente de recuperación de la espera al iniciar/reconectar. |

## 4. Reglas del negocio y restricciones

| ID | Regla | Procedencia / precisión |
|---|---|---|
| RN01 | ROJO precede a AMARILLO; AMARILLO precede a VERDE. | Orden del proyecto. |
| RN02 | Dentro del mismo nivel, embarazadas y mayores de 75 años preceden a los restantes. | Orden. No se acumulan preferencias. |
| RN03 | Dentro de igual nivel y preferencia se mantiene el orden de llegada. | Orden. En empate exacto se usa ID como decisión técnica. |
| RN04 | La edad preferente se evalúa en la fecha de llegada; se adopta edad cumplida >75 (76 o más). | Interpretación explícita; confirmar si la institución pretende otro umbral. |
| RN05 | Un CI puede tener como máximo una llegada EN_ESPERA. | Orden. Índice único parcial sobre llegada(ci) WHERE estado='EN_ESPERA'. |
| RN06 | Se permite una llegada EN_ESPERA nueva del mismo paciente aunque exista otra EN_ATENCION. | Aclaración del usuario. No aplicar unicidad sobre todos los estados activos. |
| RN07 | Registrar la llegada válida la incorpora a la cola como EN_ESPERA. | Orden. Persistir y actualizar representación coherentemente. |
| RN08 | Solo se reclasifican llegadas EN_ESPERA, y solo a un nivel estrictamente superior. | Orden. ROJO no puede subir; mismo nivel se rechaza como operación sin cambio. |
| RN09 | La reclasificación no reinicia la hora de llegada ni el tiempo esperado. | Interpretación necesaria para conservar FIFO y no ocultar retrasos. |
| RN10 | AMARILLO alerta al superar 30 min; VERDE al superar 120 min, mientras siga EN_ESPERA. | Orden. En 30:00 o 120:00 exactos aún no hay exceso. |
| RN11 | Llamar selecciona exclusivamente el frente; no permite escoger un paciente inferior. | Orden. La selección debe ser atómica frente a llamadas concurrentes. |
| RN12 | Llamar pasa EN_ESPERA a EN_ATENCION, asigna médico y registra inicio. | Orden + diseño para conservar la hora real de inicio. |
| RN13 | Finalizar atención registra fin >= inicio, diagnóstico, tratamiento y destino válido, y pasa a ATENDIDO. | Orden. Campos vacíos o inconsistentes se rechazan. |
| RN14 | REMISION exige diagnóstico presuntivo con contenido. | Orden; CHECK condicional en BD. |
| RN15 | Cada llegada tiene como máximo una atención y cada atención pertenece a exactamente una llegada y un médico. | Interpretación del flujo singular descrito. UNIQUE(id_llegada). |
| RN16 | Cada llegada pertenece a la guardia cuyo intervalo contiene su instante de registro. | Aclaración de 07:00; usar >= inicio y < fin. |
| RN17 | Una llegada de las 06:59:59 pertenece a la guardia previa; una de las 07:00:00 a la nueva. | Deducción de RN16; evita duplicar límites. |
| RN18 | Cambiar de guardia no elimina ni reinicia llegadas pendientes; la cola incluye toda llegada EN_ESPERA. | Confirmado por la usuaria: conserva la hora original y la guardia de origen. |
| RN19 | Se permite que una atención termine en otra guardia; se atribuye en reportes a la guardia de llegada. | Decisión de reporte propuesta; precisar si el docente pide otra atribución. |
| RN20 | Toda función asistencial o estadística requiere sesión válida y rol autorizado. | Aclaración del usuario. |
| RN21 | Una modificación rechazada o fallida no cambia ni el nivel persistido ni el orden visible. | Integridad necesaria para la solución. |
| RN22 | Una nueva llegada puede registrarse mientras un médico atiende; no hay un bloqueo global por consulta en curso. | Aclaración. No autoriza a dar una segunda atención simultánea a una misma llegada. |

## 5. Requisitos funcionales

| ID | Requisito verificable | Actor / reglas |
|---|---|---|
| RF01 | Validar credenciales de cuenta activa; crear sesión con su rol; informar acceso fallido sin revelar si falla usuario o contraseña. | Usuario; RN20. |
| RF02 | Cerrar sesión y regresar al acceso; impedir operaciones posteriores con la sesión cerrada. | Usuario. |
| RF03 | Buscar paciente por CI, registrar sus datos si es nuevo y validar datos personales requeridos. | Enfermera. |
| RF04 | Registrar llegada, obtener guardia por instante, asignar número y EN_ESPERA, rechazar CI ya en espera e insertar en la posición de prioridad. | Enfermera; RN01-RN07, RN16. |
| RF05 | Reclasificar por CI a una llegada que espera, validar aumento, persistir cambio y reordenar conservando instante original; mostrar movimiento del nodo. | Enfermera; RN08-RN09, RN21. |
| RF06 | Consultar sala de espera agrupada por nivel y ordenada, con color, texto del nivel, símbolo y texto de preferencia, y tiempo transcurrido visible. | Enfermera / Médico. |
| RF07 | Actualizar y mostrar alertas al superarse los umbrales de espera; eliminarlas al dejar de esperar. | Enfermera; RN10. |
| RF08 | Llamar al frente, registrar médico e inicio y cambiar a EN_ATENCION; informar cola vacía sin modificar datos. | Médico; RN11-RN12. |
| RF09 | Finalizar atención con datos validados y destino, exigiendo diagnóstico presuntivo para remisión. | Médico; RN13-RN15. |
| RF10 | Consultar estadísticas de una guardia por nivel de triaje, diagnóstico y destino. | Director; RN19. |
| RF11 | Recuperar llegadas EN_ESPERA desde BD y reconstruir la cola al iniciar/reconectar, respetando prioridad y llegadas previas. | Interno; RN18. |
| RF12 | Conservar datos personales, visitas, reclasificaciones, usuarios, médicos y atenciones en PostgreSQL. | Interno. Historial de reclasificación aprovecha el pgerd. |

## 6. Requisitos no funcionales y restricciones técnicas

| ID | Requisito / criterio de aceptación | Naturaleza |
|---|---|---|
| RNF01 | Java 17 o superior y escritorio JavaFX; etiquetas, mensajes e instrucciones en español. | Vistas FXML sin CSS propio y operaciones sin hilos creados por la aplicación. |
| RNF02 | Paquetes separados: modelo, estructuras, datos e interfaz. Servicio de aplicación en modelo coordina operaciones. | Exigido; evita que la interfaz ejecute SQL o manipule enlaces. |
| RNF03 | Cola propia con nodos/enlaces o arreglos; ninguna colección java.util representa la estructura. | Exigido. Arrays de salida para una vista son admisibles. |
| RNF04 | PostgreSQL y JDBC mediante DAO independiente; consultas parametrizadas; transacciones en cambios de estado. | Exigido + integridad y seguridad necesarias. |
| RNF05 | Toda entrada se valida; mensajes indican el campo o la regla y permiten corregir. No se exponen trazas SQL al usuario. | Exigido. |
| RNF06 | Contraseñas almacenadas con hash adaptativo con sal (p. ej., PBKDF2 de Java), jamás texto plano ni hash rápido sin sal. | Aclaración + restricción de contraseña de la orden. |
| RNF07 | Roles restringen operaciones: enfermera registra/reclasifica; médico llama/finaliza; director consulta reportes. | Diseño mínimo de autorización propuesto. |
| RNF08 | Reiniciar conserva datos confirmados y reconstruye el mismo orden de espera; fallos revierten cambios pendientes. | Integridad y recuperación. |
| RNF09 | Colores acompañados de nombres/símbolos; formularios accesibles por teclado y con etiquetas; errores legibles. | Usabilidad coherente con personal no técnico. |
| RNF10 | Una llamada simultánea no asigna dos veces la misma llegada; una operación nunca deja solo en memoria un dato confirmado distinto de BD. | Consistencia. Debe validarse al integrar varios clientes. |
| RNF11 | Inserción/reclasificación O(n), extracción/consulta de frente O(1), contador O(1), espacio O(n). | Propiedades del diseño elegido, no promesa de tiempo real. |
| RNF12 | Esperas y guardias usan una fuente de tiempo uniforme; la zona local del policlínico se fija en configuración. | Necesario para coherencia. 07:00 a 07:00 es la definición local confirmada. |

No se inventan objetivos de disponibilidad, capacidad o respuesta en milisegundos: no constan en la orden. Se pueden acordar y medir al disponer de hardware y carga.

## 7. Decisiones propuestas y dudas pendientes

Las tres aclaraciones del usuario son requisitos confirmados. Los puntos siguientes son decisiones de diseño revisables; no se presentan como hechos proporcionados:

| ID | Asunto | Decisión propuesta | Qué falta confirmar |
|---|---|---|---|
| D01 | Edad >75 | Edad cumplida en fecha de llegada >75; preferente a partir del cumpleaños 76. | Si se pretende incluir desde el cumpleaños 75, cambiar umbral y prueba. |
| D02 | Guardia al reportar | Cohorte de llegadas [07:00,07:00), incluso si se atienden después; espera pendiente continúa. | Si el reporte necesita además actividad según inicio/fin de atención. |
| D03 | Nivel del reporte | Reporte por nivel actual/final al consultar; historial permite auditar inicial y cambios. | Si se exige explícitamente agrupación por nivel inicial, modelar ese reporte por separado. |
| D04 | Atención en curso | Crear atención al llamar con fin/diagnóstico/tratamiento/destino temporalmente NULL; exigirlos al finalizar. | Pgerd los marca todos NOT NULL. Se propone corregir para conservar inicio tras reinicio. |
| D05 | Roles | ENFERMERA, MEDICO, DIRECTOR; una cuenta tiene un rol y solo MEDICO se vincula con medico. | Acumulación de roles, altas/bajas y administración gráfica no especificadas. |
| D06 | Concurrencia | Varios médicos pueden atender llegadas distintas. El llamado se serializa y se bloquea si el médico tiene una atención abierta. | Las atenciones abiertas anteriores se muestran en un desplegable para poder cerrarlas. |
| D07 | Ausencias/abandono | Solo EN_ESPERA, EN_ATENCION, ATENDIDO. | La orden no define cancelación, abandono o paciente ausente; no se inventa un cuarto estado. |
| D08 | Longitud de CI | Mantener char(11) del pgerd, tratar como texto y conservar ceros iniciales. | Si el dominio admite documentos de otra longitud, revisar tipo y validación. |
| D09 | Horario de verano | Delimitar por 07:00 local en ambos días. | En cambios de zona/horario estacional ese intervalo puede no ser 24 horas físicas; confirmar si el “24 horas” es nominal o duración exacta. |
| D10 | Triaje | Personal clínico asigna nivel; el programa no diagnostica ni asigna gravedad automáticamente. | Nada adicional para la entrega. |

## 8. Modelo de dominio y cardinalidades

Elementos: Paciente, Llegada, Guardia, Medico, Atencion, Reclasificacion, NivelTriaje, EstadoLlegada, DestinoPaciente, Diagnostico, Usuario. Cola y Nodo son clases de diseño; no entidades clínicas del dominio.

| Origen | Relación | Destino | Multiplicidad |
|---|---|---|---|
| Paciente | registra | Llegada | Paciente 1 — Llegada 0..*. Cada llegada tiene exactamente un paciente. |
| Guardia | recibe | Llegada | Guardia 1 — Llegada 0..*. Cada llegada tiene una guardia. |
| Llegada | origina | Atencion | Llegada 1 — Atencion 0..1. Cada atención tiene una llegada. |
| Medico | realiza | Atencion | Medico 1 — Atencion 0..*. Cada atención tiene un médico. |
| Llegada | registra cambios | Reclasificacion | Llegada 1 — Reclasificacion 0..*. |
| NivelTriaje | clasifica actualmente | Llegada | NivelTriaje 1 — Llegada 0..*. |
| EstadoLlegada | establece estado | Llegada | EstadoLlegada 1 — Llegada 0..*. |
| NivelTriaje | anterior / nuevo | Reclasificacion | Dos asociaciones distintas, 1 — 0..* cada una. |
| Diagnostico | clasifica resultado | Atencion | Diagnostico 0..1 en atención en curso; exactamente 1 al finalizar. |
| DestinoPaciente | indica resultado | Atencion | DestinoPaciente 0..1 en curso; exactamente 1 al finalizar. |
| Usuario | identifica acceso de médico | Medico | Usuario 0..1 — Medico 0..1; solo rol MEDICO obliga a vínculo. |

La cola referencia llegadas, no las posee con composición: una llegada sigue existiendo en BD después de salir de la espera. Atencion tampoco es una subclase de Llegada.

## 9. Modelo de casos de uso

Límite del sistema: **Sistema de atención priorizada del cuerpo de guardia**.

| ID | Caso de uso | Actor asociado |
|---|---|---|
| CU01 | Autenticarse | Usuario |
| CU02 | Cerrar sesión | Usuario |
| CU03 | Registrar llegada | Enfermera |
| CU04 | Registrar paciente | Enfermera; extensión condicionada de CU03 |
| CU05 | Reclasificar llegada | Enfermera |
| CU06 | Consultar sala de espera | Enfermera, Médico |
| CU07 | Mostrar alerta de espera | Se ejecuta como extensión de CU06 cuando hay umbral superado. |
| CU08 | Llamar siguiente paciente | Médico |
| CU09 | Finalizar atención | Médico |
| CU10 | Consultar estadísticas de guardia | Director |

Relaciones para EA:

- Generalización: Enfermera -> Usuario; Médico -> Usuario; Director -> Usuario (flecha al actor general).
- CU04 **extend** CU03, condición [paciente inexistente], punto de extensión “identificar paciente”. La flecha sale de CU04 hacia CU03. El registro de paciente no ocurre para todas las llegadas; por eso se usa extend, no include.
- CU07 **extend** CU06, condición [hay llegada AMARILLA con espera >30 min o VERDE >120 min], punto “actualizar tiempos”. La flecha sale de CU07 hacia CU06.
- CU01 es precondición de las funciones protegidas. No se dibuja include de autenticación en cada acción: una sesión sirve a varias operaciones.
- CU08 y CU09 son objetivos separados en momentos distintos; no se relacionan con include ni extend entre sí.
- El agrupamiento por triaje, diagnóstico y destino son variantes de CU10, no obligatoriamente tres CU independientes.

### CU01 Autenticarse

Actor: Usuario. Disparador: abrir acceso y enviar usuario/contraseña. Precondición: conexión disponible. Postcondición de éxito: sesión válida con identidad y rol; contraseña no se conserva en texto en memoria más de lo necesario.

Flujo: (1) mostrar acceso; (2) recibir credenciales; (3) validar campos; (4) buscar cuenta activa y comprobar hash; (5) crear sesión y mostrar funciones permitidas.

Alternativas: campos vacíos -> “Introduzca usuario y contraseña”; credenciales incorrectas/inactiva -> “Usuario o contraseña incorrectos”; fallo BD -> “No se pudo iniciar sesión. Compruebe la conexión e inténtelo de nuevo”. No crear sesión en errores.

### CU03 Registrar llegada

Actor: Enfermera. Precondición: sesión ENFERMERA. Disparador: llega paciente. Éxito: paciente identificado, visita persistida EN_ESPERA en la guardia correcta y nodo situado según prioridad.

Flujo: (1) introducir CI y recuperar paciente; (2) si no existe ejecutar CU04; (3) introducir motivo, nivel y embarazo; (4) validar entradas y ausencia de otra EN_ESPERA; (5) obtener instante original y guardia; (6) guardar llegada en transacción; (7) insertar en cola; (8) mostrar número y actualizar sala.

Alternativas: CI ya EN_ESPERA -> “Este paciente ya tiene una llegada en espera”; CI solo EN_ATENCION -> continuar; datos inválidos -> señalar campo; BD no disponible -> no incorporar nodo y “No se pudo registrar la llegada”; conflicto único concurrente -> mismo mensaje de duplicado. Si se confirma BD pero falla actualización de memoria, reconstruir cola antes de permitir la siguiente operación.

### CU05 Reclasificar llegada — funcionalidad elegida para IS2

Actor: Enfermera. Disparador: empeora un paciente en espera. Precondiciones: sesión ENFERMERA, cola sincronizada con BD. Entradas: CI, nuevo nivel y motivo del cambio (el motivo proviene del modelo previo pgerd). Éxito: nivel actualizado en BD e historial, mismo número, instante y condición preferente, nueva posición visible. Garantía de fallo: ningún cambio clínico parcial.

Flujo principal:

1. La enfermera introduce CI, nuevo nivel y motivo.
2. La interfaz valida campos y selección; el servicio vuelve a validar las reglas de negocio y autorización.
3. La cola localiza la única llegada EN_ESPERA del CI.
4. Se verifica que el nuevo nivel es estrictamente superior al actual.
5. El DAO actualiza la llegada condicionalmente (ID, estado e igual nivel esperado), inserta historial y confirma la transacción.
6. El servicio vuelve a cargar todas las llegadas EN_ESPERA y construye una cola nueva con el mismo comparador; conserva identidad, hora original y condición preferente. La operación local `ColaPrioridad.reclasificar` también existe y tiene pruebas independientes.
7. El controlador confirma “Llegada reclasificada”. La futura interfaz representará el desplazamiento del nodo y conservará el tiempo de espera; la GUI está aplazada.

Alternativas y excepciones:

| Punto | Situación | Respuesta / garantía |
|---|---|---|
| 2 | CI vacío o inválido; nivel sin selección; motivo vacío | Indicar campo; no llamar al DAO ni modificar cola. |
| 2 | Cuenta sin rol o sesión cerrada | “No tiene permiso para reclasificar”; sin cambios. |
| 3 | Cola vacía o CI no está EN_ESPERA | “No hay una llegada en espera para este carné”; sin cambios. |
| 4 | Mismo nivel o descenso | “La reclasificación debe aumentar la prioridad”; sin cambios. |
| 4 | Ya ROJO | “El paciente ya tiene la máxima prioridad”; sin cambios. |
| 5 | SQLException / historial no insertado | Rollback; “No se pudo guardar la reclasificación. No se realizaron cambios”; cola intacta. |
| 5 | UPDATE afecta 0 filas por cambio concurrente | Rollback, reconstruir cola; “La llegada cambió. Actualice la espera e inténtelo de nuevo”. |
| 6 | Actualización local inesperadamente falla después de commit | Reconstruir desde BD; no afirmar rollback de un commit ya confirmado. Si no se puede reconstruir, bloquear nuevas mutaciones hasta reconectar y avisar. |

No se reinicia el tiempo de alerta ni se usa la hora de reclasificación como nueva hora FIFO.

### CU06 Consultar sala de espera

Actores: Enfermera, Médico. Precondición: sesión correspondiente. Flujo: obtener instantánea ordenada, agrupar por nivel, mostrar número/nombre/condición/espera con color y texto; actualizar tiempos; ejecutar CU07 si se supera umbral. Cola vacía -> “No hay pacientes en espera”. No hay efecto sobre prioridad.

### CU08 Llamar siguiente paciente

Actor: Médico. Precondición: sesión MEDICO vinculada a médico. Flujo: solicitar siguiente; verificar frente y versión de espera bajo control de concurrencia; guardar EN_ATENCION y atención con inicio en transacción; extraer exactamente ese frente; actualizar sala y mostrar datos de consulta. Cola vacía -> “No hay pacientes en espera”; sin insert ni extracción. Error BD -> rollback, conservar frente y mostrar mensaje. Llamada concurrente -> volver a consultar frente, nunca atender dos veces la misma llegada.

En el flujo implementado, la transacción aplica el bloqueo antes de verificar si el médico tiene alguna atención abierta. Si la tiene, la llamada se rechaza sin cambiar la cola.

### CU09 Finalizar atención

Actor: Médico que atiende. Precondición: llegada EN_ATENCION asignada. Flujo: introducir diagnóstico, tratamiento y destino; si REMISION exigir presuntivo; validar fin >= inicio; guardar atención y ATENDIDO en una transacción; confirmar. Error -> conservar EN_ATENCION, datos de formulario y posibilidad de reintentar. No insertar de nuevo la llegada en la cola.

### CU10 Consultar estadísticas de guardia

Actor: Director. Precondición: sesión DIRECTOR. Flujo: elegir fecha de inicio de guardia; calcular [07:00,07:00 siguiente); consultar llegadas por triaje y atenciones finalizadas de esa cohorte por diagnóstico/destino; indicar denominador y periodo en la pantalla. Sin resultados -> cantidades cero o “Sin datos”, no error. Diagnósticos/destinos no se cuentan en atenciones en curso. Error -> “No se pudo consultar el reporte”.

## 10. Diseño de clases de la funcionalidad elegida

Diseño mínimo propuesto. Nombres y firmas son contrato para implementación, no evidencia de clases Java ya existentes.

| Paquete | Clase / tipo | Atributos y operaciones relevantes |
|---|---|---|
| modelo | Paciente | ci:String; nombre:String; fechaNacimiento:LocalDate; sexo:String; direccion:String; telefono:String; edadEn(fecha):int |
| modelo | Llegada | numero:long; paciente:Paciente; fechaHora:LocalDateTime; motivo:String; nivel:NivelTriaje; embarazada:boolean; estado:EstadoLlegada; guardia:Guardia; esPreferente():boolean; validarReclasificacion(nuevo):void; conNivel(nuevo):Llegada |
| modelo | NivelTriaje (enum) | ROJO(1), AMARILLO(2), VERDE(3); orden:int |
| modelo | EstadoLlegada (enum) | EN_ESPERA, EN_ATENCION, ATENDIDO |
| modelo | Guardia | inicio:LocalDateTime; fin:LocalDateTime; contiene(instante):boolean |
| modelo | Usuario / Sesion | Usuario: id,nombre,hash,rol,activo,codigoMedico opcional. Sesion:usuario; exigirRol(rol):void |
| modelo | ServicioGuardia | cola:ColaPrioridad; llegadaDAO:LlegadaDAO; sesion:Sesion; reclasificar(ci,nuevo,motivo):void; registrarLlegada(...); llamarSiguiente(...); finalizarAtencion(...); reconstruirEspera():void |
| estructuras | ColaPrioridad | frente:NodoEspera; cantidad:int; insertar(llegada):void; extraer():Llegada; frente():Llegada; estaVacia():boolean; tamano():int; buscarPorCI(ci):Llegada; reclasificar(ci,nuevo):void; antesDe(a,b):boolean; aArreglo():Llegada[] |
| estructuras | NodoEspera | dato:Llegada; siguiente:NodoEspera |
| datos | LlegadaDAO | conexion JDBC; reclasificarPersistida(numero,nivelEsperado,nuevo,motivo):void; cargarEnEspera():Llegada[]; demás operaciones de persistencia. |
| interfaz | VistaSalaEspera (boundary) | solicitarReclasificacion():void; validarCampos():boolean; mostrarError(mensaje):void; mostrarConfirmacion(mensaje):void |
| interfaz | PanelEspera (boundary) | representar(llegadas:Llegada[]):void; animarCambio(numero):void; actualizarTiempos(ahora):void |

Relaciones UML:

- VistaSalaEspera depende de ServicioGuardia y de PanelEspera.
- ServicioGuardia tiene una referencia a ColaPrioridad, LlegadaDAO y Sesion.
- ColaPrioridad compone 0..* NodoEspera. NodoEspera referencia 0..1 siguiente y exactamente 1 Llegada.
- Llegada referencia 1 Paciente, 1 Guardia, 1 NivelTriaje y 1 EstadoLlegada.
- LlegadaDAO depende de Llegada y de java.sql.Connection / PreparedStatement.
- PanelEspera depende de Llegada; no del NodoEspera interno ni de SQL.
- La sesión autoriza antes de acceder al dato; no basta con ocultar un botón.

### Contrato mínimo entre capas

1. Modelo conserva CI como String, ID como long y nivel como enum; fecha original inmutable. El nivel y el estado no se modifican directamente desde la interfaz. En el prototipo Llegada es un record inmutable; conNivel devuelve una copia y la cola reemplaza el dato del nodo, por lo que la UI debe volver a solicitar la instantánea.
2. La cola contiene exclusivamente EN_ESPERA y aplica una única función de prioridad. `frente()`/`extraer()` devuelven null si está vacía; `reclasificar()` rechaza ausente o cambio inválido con excepción de dominio. El servicio traduce a mensaje en español.
3. DAO usa parámetros JDBC, transacción propia para UPDATE + historial y verifica filas afectadas. Lanza error de persistencia, no muestra ventanas ni altera enlaces.
4. Servicio autoriza y valida, confirma BD primero, aplica cambio determinista a cola después. En fallo antes de commit la cola permanece igual. En desajuste posterior reconstruye antes de continuar.
5. UI entrega entradas, presenta errores y renderiza una instantánea; mantiene la recepción habilitada durante otras consultas. SQL y manipulación de nodos no viven en eventos Swing.
6. Al usar varios clientes, toda mutación de espera y selección del frente debe serializarse en BD y reconstruir la cola desde los datos bloqueados; una cola local desactualizada no basta para elegir al siguiente.

El mecanismo concreto de bloqueo debe implementarse y probarse con el DAO; no se presupone que un `synchronized` local coordine dos instalaciones.

### Comparador único de prioridad

Para una llegada L se define la clave:

`(L.nivel.orden, L.esPreferente() ? 0 : 1, L.fechaHoraOriginal, L.numero)`

Se ordena ascendente. La preferencia nunca vence a un nivel clínico superior. La edad se obtiene del nacimiento y de la fecha original; no cambia a mitad de espera por un cumpleaños.

La inserción recorre hasta la posición correspondiente. Para reclasificar se valida antes de desenlazar, se encuentra y retira el nodo, se reemplaza su dato por la copia con nuevo nivel y se reinserta. El tamaño final no cambia. Para extraer se devuelve el frente y se avanza el enlace; si era el único nodo, el frente queda null y el contador en cero.

## 11. Secuencias para EA

### SD05 Reclasificar llegada: secuencia completa de la funcionalidad

Líneas de vida, de izquierda a derecha: Enfermera, vista:VistaSalaEspera, servicio:ServicioGuardia, sesion:Sesion, cola:ColaPrioridad, llegada:Llegada, dao:LlegadaDAO, bd:PostgreSQL, panel:PanelEspera.

| Nº | Mensaje | Resultado / fragmento |
|---|---|---|
| 1 | Enfermera -> vista: solicitarReclasificacion(ci,nuevo,motivo) | Inicio. |
| 2 | vista -> vista: validarCampos() | alt [inválidos]: mostrarError, fin. |
| 3 | vista -> servicio: reclasificar(ci,nuevo,motivo) | Solo campos válidos. |
| 4 | servicio -> sesion: exigirRol(ENFERMERA) | alt [sin permiso]: error, fin. |
| 5 | servicio -> cola: buscarPorCI(ci) | alt [null/vacía]: error, fin. |
| 6 | servicio -> llegada: validarReclasificacion(nuevo) | alt [no aumenta/no espera]: error, fin. |
| 7 | servicio -> dao: reclasificarPersistida(numero,nivelAnterior,nuevo,motivo) | Inicio transacción JDBC. |
| 8 | dao -> bd: UPDATE llegada ... WHERE id=? AND estado='EN_ESPERA' AND nivel=? | Parámetros; exigir 1 fila. |
| 9 | dao -> bd: INSERT reclasificacion(...) | Historial en misma transacción. |
| 10 | dao -> bd: COMMIT | alt [cualquier error en 8/9]: ROLLBACK y error, sin modificar cola. |
| 11 | servicio -> cola: reclasificar(ci,nuevo) | Solo tras commit. |
| 12 | cola -> llegada: validarReclasificacion(nuevo) | Retirar nodo; reemplazar por conNivel(nuevo); insertar con comparador. |
| 13 | servicio --> vista: éxito | alt [fallo de sincronización postcommit]: reconstruir desde DAO; advertir si requiere reconexión. |
| 14 | vista -> panel: representar(cola.aArreglo()), animarCambio(numero) | No exponer NodoEspera. |
| 15 | vista -> vista: mostrarConfirmacion("Llegada reclasificada") | Fin. |

Dibujar fragmentos combinados `alt`, mensajes de retorno y activaciones. La transacción incluye actualización e historial, no el tiempo que la enfermera llena el formulario. Si se dibuja una BD como participante, usar estereotipo database; no convertirla en actor del diagrama de casos de uso.

### SD-E01 Insertar una llegada en la cola

ServicioGuardia -> ColaPrioridad.insertar(llegada); cola -> llegada: comprobar EN_ESPERA; `alt [frente==null o nueva precede al frente]` crear NodoEspera y enlazar al frente; `else` `loop [hay siguiente que precede a nueva]` avanzar; crear nodo, enlazar siguiente y anterior; cantidad++; devolver. Probar inserción al inicio, medio y final. La persistencia de CU03 se representa en su secuencia completa antes de esta operación.

### SD-E02 Consultar y extraer el frente

ServicioGuardia -> ColaPrioridad.frente(); `alt [vacía]` devolver null sin tocar BD; `else` comprobar/persistir inicio de atención en DAO; confirmado -> ColaPrioridad.extraer(); guardar referencia, frente=frente.siguiente, cantidad--; devolver llegada. La secuencia completa de CU08 debe conservar extracción después de confirmación para no perder paciente por un fallo SQL.

### SD-E03 Reubicar por reclasificación en la estructura

ServicioGuardia -> ColaPrioridad.reclasificar(ci,nuevo); buscar por CI; `alt [ausente]` excepción; validar nuevo nivel antes de cambiar enlaces; `alt [es frente]` frente=nodo.siguiente `else` anterior.siguiente=nodo.siguiente; crear copia conNivel(nuevo); reutilizar insertarNodo con el mismo nodo; contador final igual al inicial; devolver. FIFO usa instante original.

## 12. Estados de Llegada

Estado inicial -> EN_ESPERA por `registrarLlegada [datos válidos y sin otra espera del CI] / insertar en cola`.

EN_ESPERA -> EN_ESPERA por `reclasificar [nuevo orden < actual] / persistir cambio y reubicar`. Esta transición interna no genera una visita nueva. La alerta es una condición derivada, no un estado clínico.

EN_ESPERA -> EN_ATENCION por `llamarSiguiente [es frente y persistencia confirmada] / quitar de cola, asignar médico, registrar inicio`.

EN_ATENCION -> ATENDIDO por `finalizarAtencion [datos completos; fin>=inicio; presuntivo si remisión] / registrar fin y resultado`.

ATENDIDO -> estado final. No hay transición de vuelta ni descenso de triaje. El registro de otra llegada del paciente crea otra instancia independiente, incluso mientras esta está EN_ATENCION.

## 13. Datos: DER, modelo físico y 3FN

Se mantiene la base de nueve tablas del pgerd y se incorporan `guardia` y `usuario`. No es correcto afirmar que la imagen de cuatro tablas refleja las necesidades de autenticación o la delimitación de guardias.

| Tabla | Clave y atributos | Integridad principal |
|---|---|---|
| paciente | ci char(11) PK; nombre, fecha_nacimiento, sexo, direccion, telefono | NOT NULL y no vacíos en datos requeridos; nacimiento no posterior al registro validado por aplicación. |
| medico | codigo varchar(10) PK; nombre, especialidad, registro_profesional | Registro profesional UNIQUE, no vacío. |
| nivel_triaje | codigo varchar(10) PK; descripcion, orden smallint, espera_max_min integer NULL | ROJO/1/NULL, AMARILLO/2/30, VERDE/3/120; orden UNIQUE. |
| estado_llegada | codigo varchar(15) PK; descripcion | EN_ESPERA, EN_ATENCION, ATENDIDO. |
| destino_paciente | codigo varchar(15) PK; descripcion | ALTA, REMISION, OBSERVACION. |
| diagnostico | id_diagnostico integer identity PK; nombre varchar(120) | Nombre no vacío; UNIQUE para no fragmentar reportes por duplicados exactos. |
| guardia | inicio timestamp PK; fin timestamp | Inicio 07:00; fin=inicio+1 día local; fin>inicio. |
| usuario | id_usuario integer identity PK; nombre_usuario, hash_contrasena, rol, activo, codigo_medico NULL FK | Usuario UNIQUE; rol válido; vínculo médico obligatorio solo para MEDICO; codigo_medico UNIQUE si existe. |
| llegada | id_llegada integer identity PK; ci FK; fecha_hora_llegada; motivo_consulta; nivel_triaje FK; embarazada; estado FK; inicio_guardia FK | Índice único parcial EN_ESPERA por CI; nivel y estado válidos; fecha en intervalo de guardia comprobada por trigger o servicio transaccional. |
| reclasificacion | id_reclasificacion integer identity PK; id_llegada FK; nivel_anterior FK; nivel_nuevo FK; fecha_hora; motivo | Nivel nuevo superior (trigger/comprobación transaccional contra catálogo); motivo no vacío. |
| atencion | id_atencion integer identity PK; id_llegada UNIQUE FK; codigo_medico FK; hora_inicio; hora_fin NULL; id_diagnostico NULL FK; tratamiento NULL; destino NULL FK; diagnostico_presuntivo NULL | En curso: campos finales NULL. Final: fin>=inicio y resultado completo. REMISION exige presuntivo. Estado y atención se actualizan juntos. |

`NULL` temporal en atención es una corrección deliberada del modelo previo. Alternativa válida: guardar inicio/médico en otra tabla de atención en curso y crear atención final al terminar; no se elige porque duplicaría un concepto innecesariamente.

Normalización:

- **1FN:** valores atómicos; cada teléfono es un dato único del alcance, no una lista; una fila por llegada, atención y reclasificación.
- **2FN:** claves primarias simples; los atributos describen su fila completa. No se usa (CI, fecha) como clave de visita.
- **3FN:** datos del paciente no se repiten en llegada; datos del médico no se repiten en atención; descripciones de nivel/estado/destino y nombre de diagnóstico están en catálogos. No se persisten edad, minutos de espera ni posición de cola, pues se derivan.
- `guardia.fin` es redundancia intencional controlada por CHECK respecto al inicio; podría derivarse. Se explicita por claridad de intervalos, no por una falsa dependencia de otra entidad.

Restricciones que requieren más que un CHECK de fila: llegada dentro de la guardia referida; prohibir descenso comparando orden de catálogo; compatibilidad entre estado de llegada y atención; impedir doble llamada concurrente. Deben mostrarse como reglas de integridad en EA y materializarse con transacciones/triggers/bloqueos del diseño físico. Un CHECK no puede resolver arbitrariamente todas las reglas entre tablas.

### Consultas a modelar como elementos SQL en EA

Todas parametrizan `inicio_guardia` y muestran la misma cohorte por llegada. Evitar BETWEEN con ambos extremos inclusivos.

| ID | Consulta | Origen y agregación |
|---|---|---|
| Q01 | Llegadas por nivel de triaje | llegada filtrada por inicio_guardia; GROUP BY nivel_triaje. Incluye cero por catálogo si se necesita tabla completa. |
| Q02 | Atenciones finalizadas por diagnóstico | llegada JOIN atencion JOIN diagnostico; hora_fin IS NOT NULL; GROUP BY diagnóstico. |
| Q03 | Atenciones finalizadas por destino | llegada JOIN atencion JOIN destino_paciente; hora_fin IS NOT NULL; GROUP BY destino. |
| Q04 | Resumen de guardia por estado | llegada; GROUP BY estado. Evidencia pendientes y finalizadas, evita confundir “llegadas” con “atenciones”. |
| Q05 | Tiempo de espera promedio y máximo por triaje de atenciones iniciadas | atencion.hora_inicio - llegada.fecha_hora_llegada; GROUP BY nivel. Indicar que es nivel actual/final. |
| Q06 | Pacientes pendientes con exceso de espera | toda llegada EN_ESPERA, incluso de guardias anteriores; triaje AMARILLO/VERDE y ahora-fecha > umbral; orden de prioridad. |

Los elementos SQL de EA deben tener dependencies a las tablas que leen. Los archivos SQL ejecutables son parte del entregable de datos; este documento no sustituye la generación ni ejecución de esos scripts.

## 14. Ejemplos verificables de prioridad y límites

### Situación del enunciado

Misma guardia, 23/11/2026:

| ID | Hora | Nivel | Condición | Paso |
|---|---|---|---|---|
| L1 | 08:00 | VERDE | Ordinaria | Primera llegada. |
| L2 | 08:05 | VERDE | Ordinaria | Segunda verde. |
| L3 | 08:10 | AMARILLO | Ordinaria | Se sitúa antes de las verdes. |
| L4 | 08:15 | AMARILLO | Embarazada | Se sitúa antes de L3. |

Antes de reclasificar: **L4, L3, L1, L2**.

A las 08:20 L2 se reclasifica VERDE -> ROJO por empeoramiento: **L2, L4, L3, L1**. L2 conserva las 08:05 como instante de llegada y 15 minutos de espera a las 08:20.

### Desempates y preferencia

Un ROJO ordinario de las 08:30 va antes que una AMARILLA embarazada de las 08:00. Entre AMARILLOS, una persona de 76 años de las 08:05 y una embarazada de las 08:10 quedan en ese orden; ninguna condición vence a la otra. Una persona con ambas condiciones conserva la misma preferencia y FIFO. A igualdad exacta de instante se ordena por ID ascendente.

### Edad, guardia y repetición

Fecha de llegada 23/11/2026: nacimiento 23/11/1950 -> 76 años, preferente; nacimiento 24/11/1950 -> 75, no preferente bajo D01.

23/11/2026 06:59:59 pertenece a guardia de 22/11/2026 07:00; 23/11/2026 07:00 pertenece a guardia de 23/11/2026 07:00; 24/11/2026 07:00 pertenece a la siguiente.

CI X con L10 EN_ATENCION: registrar L11 EN_ESPERA es válido. Registrar L12 EN_ESPERA mientras L11 siga en espera se rechaza. Si se reclasifica por CI X, se modifica L11, nunca L10.

### Alertas

AMARILLO que llegó a las 08:00: a las 08:30:00 no supera el límite; a las 08:30:01 sí. VERDE: a las 10:00:00 no supera dos horas; a las 10:00:01 sí. Reclasificar VERDE a AMARILLO tras 40 minutos produce alerta según el nuevo nivel y los 40 minutos originales.

## 15. Pruebas documentadas de CU05 y de la estructura

Las pruebas son especificaciones de aceptación y base para JUnit. Solo se consideran ejecutadas cuando exista evidencia de ejecución; un caso dibujado en EA no equivale a una prueba automatizada superada.

| ID | Preparación y entrada | Resultado esperado | Nivel / trazabilidad |
|---|---|---|---|
| CP01 | Cola vacía; frente(), extraer(), tamano(), estaVacia(). | null, null, 0, true; no excepción ni cambio de contador. | Unitario; RNF03, CU08. |
| CP02 | Cola vacía; reclasificar CI inexistente a ROJO. | Error “no hay llegada en espera”; tamaño 0; DAO nunca invocado. | Unitario + servicio; CU05 A3. |
| CP03 | Cola de un elemento VERDE; reclasificarlo a ROJO. | Mismo número/paciente/instante, nivel ROJO, tamaño 1, sigue al frente. | Unitario; RN08-RN09, CU05. |
| CP04 | Cola de un elemento; extraer y consultar otra vez. | Devuelve ese elemento; frente null, tamaño 0, vacía true. | Unitario; sin enlaces residuales. |
| CP05 | Datos L1-L4 del ejemplo; L2 VERDE -> ROJO. | Orden L2,L4,L3,L1; tamaño 4 y sin duplicados. | Unitario; RN01-RN03, CU05. |
| CP06 | Mismo nivel solicitado o AMARILLO -> VERDE. | Rechazo; orden, nivel y tamaño idénticos; DAO no invocado. | Unitario/servicio; RN08. |
| CP07 | Llegada ROJA; solicitar nuevo nivel. | Máxima prioridad o cambio inválido; sin modificación. | Unitario; RN08. |
| CP08 | CI no está en cola, aunque figure en BD EN_ATENCION. | Rechazo de reclasificación; no modifica esa atención. | Servicio; RN06, RN08. |
| CP09 | CI vacío, nivel null o motivo sin contenido. | Error de campo; sin llamada de persistencia ni cambio de cola. | Servicio/UI; RNF05. |
| CP10 | Sesión DIRECTOR o cerrada; reclasificar. | Acceso denegado; DAO y cola no cambian. | Servicio; RN20, RNF07. |
| CP11 | DAO falla al actualizar o insertar historial. | Rollback total; nivel/orden local y persistido anterior; mensaje claro. | Integración JDBC; RN21. |
| CP12 | UPDATE condicional afecta 0 filas por cambio simultáneo. | Sin historial parcial; reconstrucción y mensaje de conflicto. | Integración JDBC; RNF10. |
| CP13 | Commit correcto seguido de fallo al actualizar cola. | Reconstruir desde BD; no informar “sin cambios” tras commit. No permitir mutar si reconstrucción falla. | Integración/servicio; RN21. |
| CP14 | Reclasificar L2 y reiniciar aplicación. | BD e historial correctos y misma cola al recuperar. | Sistema; RF11. |
| CP15 | Dos preferentes del mismo nivel, uno por edad y otro por embarazo. | FIFO por hora original; ambas condiciones no se acumulan. | Unitario; RN02-RN04. |
| CP16 | Llegadas al mismo instante y categoría, ID distintos. | ID ascendente, estable tras reconstrucción. | Unitario; RN03. |
| CP17 | Persona cumple 76 ese día y otra aún tiene 75. | Primera preferente; segunda ordinaria bajo D01. | Unitario del modelo. |
| CP18 | Dos guardias, instantes 06:59:59 y 07:00:00. | Cada llegada en una sola guardia correcta. Pendientes anteriores siguen en cola. | Integración; RN16-RN18. |
| CP19 | CI con atención en curso, se crea otra llegada. | Nueva espera permitida; segunda espera concurrente rechazada. | Integración BD; RN05-RN06. |
| CP20 | AMARILLO en 30:00/30:01 y VERDE en 120:00/120:01. | Solo los segundos instantes generan alerta. | Unitario con reloj controlado; RN10. |
| CP21 | Dos médicos llaman simultáneamente y un solo paciente espera. | Solo uno recibe la llegada; otra llamada informa vacía/cambio; una sola atención. | Integración con dos conexiones; RN11. |
| CP22 | Finalizar REMISION con presuntivo vacío o fin antes de inicio. | Rechazo y permanece EN_ATENCION; válido -> ATENDIDO. | Integración; RN13-RN14. |

### JUnit mínimo requerido

Al implementar, crear una clase de pruebas `ColaPrioridadTest` y cubrir como mínimo CP01/CP02 (vacía) y CP03/CP04 (un elemento), más CP05/CP06 porque validan el núcleo de la funcionalidad elegida. Usar objetos de modelo reales y hora fija para que las pruebas no dependan del reloj del equipo. El DAO se prueba aparte contra una BD de prueba; no es necesario levantar PostgreSQL para probar enlaces y prioridad.

No usar una lista java.util como implementación auxiliar de la cola bajo prueba. Para comprobar orden pueden extraerse y compararse referencias/IDs con aserciones JUnit. El fallo del DAO debe probar que `reclasificar` no se ejecutó localmente, no solo que apareció una excepción.

## 16. Organización RUP y entrega en Enterprise Architect

Paquetes sugeridos en el modelo:

1. **00 Fuentes y decisiones**: alcance, glosario, reglas, aclaraciones confirmadas y D01-D10.
2. **01 Requisitos**: elementos Requirement RF01-RF12 y RNF01-RNF12; diagrama de casos de uso CU01-CU10 con actores y relaciones indicadas.
3. **02 Análisis**: diagrama de dominio y descripciones expandidas de CU principales.
4. **03 Diseño CU05**: diagrama de clases de las cuatro capas y secuencia SD05 con validaciones, fallos y transacción; secuencias de estructura SD-E01/02/03; estados de Llegada.
5. **04 Datos PostgreSQL**: DER lógico, modelo físico, restricciones, consultas Q01-Q06 y referencias a scripts de creación/datos.
6. **05 Pruebas**: Test Cases CP01-CP22, escenarios y resultado esperado; referencia a pruebas JUnit y evidencia de ejecución cuando exista.

En RUP: Inicio delimita alcance y actores; Elaboración valida reglas, CU05, arquitectura, datos y riesgos; Construcción implementa y prueba por iteración; Transición valida con usuarios y entrega configuración/ejecución. Es una aplicación de RUP a la documentación, no una afirmación de que se completaron las cuatro fases.

Trazas recomendadas: caso de uso -> requisito mediante trace; clase/colaboración -> CU05 mediante realize; prueba -> requisito/caso mediante verify o trace según perfil de EA; consulta -> tablas mediante dependency. En diagramas de diseño, diferenciar boundary/control/entity de clase Java cuando se use un estereotipo: un nombre estereotipado no sustituye una firma verificable.

### Lista de revisión de la entrega IS2

- Actores correctos; autenticación y autorización visibles; paciente como entidad.
- Relaciones extend condicionadas y flechas correctas; sesión como precondición.
- CU05 expandido, clases en las cuatro capas y secuencia con campos inválidos, reglas, rollback y fallo postcommit.
- Una regla de prioridad compartida para insertar, reconstruir y reclasificar.
- Estados sin inventar abandono ni reiniciar visita al reclasificar.
- DER/físico actualizados para guardia, usuario y atención en curso; cardinalidades y claves consistentes.
- SQL de reportes con denominador, cohorte y límites explícitos; creación y datos reproducen L1-L4.
- Pruebas vacía/un elemento implementadas con JUnit y resultado documentado; especificaciones adicionales para integridad y concurrencia.
- Antes de afirmar “coherente con código”, verificar nombres, firmas, transacciones y mensajes contra la implementación Java real.

## 17. Evidencia del prototipo parcial ejecutado

Se añadió `prototipo-cola/`, con seis clases Java de producción (`Paciente`, `Llegada`, `NivelTriaje`, `EstadoLlegada`, `ColaPrioridad`, `NodoEspera`) y `ColaPrioridadTest`. El 23/11/2026 se ejecutó `mvn -B test` con JDK 21 y compilación `release 17`: **BUILD SUCCESS; 12 pruebas ejecutadas, 0 fallos, 0 errores, 0 omitidas**. Evidencia conservada en `prototipo-cola/target/surefire-reports/cu.policlinico.estructuras.ColaPrioridadTest.txt` y su XML.

Estas pruebas automatizan el comportamiento local de la cola y los casos de vacía/un elemento exigidos por la guía. No prueban aún persistencia, autenticación, ventanas, reportes o concurrencia. Esas capas permanecen como diseño propuesto y sus casos de integración de la sección 15 siguen pendientes.

La firma real de Llegada es un record inmutable con numero, paciente, fechaHora, nivel, embarazada y estado. Aún no incorpora motivo ni vínculo a Guardia: el prototipo concentra la funcionalidad de prioridad. `conNivel` devuelve una copia, y la cola reemplaza el dato del nodo sin permitir modificaciones externas que desordenen enlaces. La instantánea de la UI debe renovarse después del cambio.

## 18. Integración de fase 5: actualización del núcleo y del diseño

La fase 5 incorpora implementación real de `datos`, `servicio` y `controlador` además del modelo y la estructura. La GUI se aplaza por indicación de la usuaria. Esta sección actualiza las partes de las secciones 10 y 11 que representaban la futura interfaz; no se debe presentar VistaSalaEspera o PanelEspera como clases implementadas.

### Contratos reales

`datos.LlegadaDAO` es una interfaz y `datos.LlegadaJdbcDAO(DataSource)` su implementación JDBC. El DAO proporciona:

- `registrarLlegada(Paciente,String motivo,NivelTriaje,boolean embarazada,LocalDateTime):Llegada`, con número generado por PostgreSQL.
- `llamarSiguiente(String codigoMedico,LocalDateTime):Llegada`, o null cuando no hay espera. La BD decide el frente de forma atómica, sin confiar en una copia local potencialmente obsoleta.
- `finalizarAtencion(long numero,String codigoMedico,int diagnostico,String tratamiento,String destino,String presuntivo,LocalDateTime):void`.
- `cargarEnEspera():Llegada[]`.
- `reclasificarPersistida(long numero,NivelTriaje anterior,NivelTriaje nuevo,String motivo,LocalDateTime):void`.

Los cinco métodos propagan SQLException; no muestran ventanas. `UsuarioDAO.buscarActivo(String):UsuarioCuenta` y `UsuarioJdbcDAO` recuperan la cuenta activa. UsuarioCuenta contiene ID, nombre, hash, rol y código de médico opcional; no entrega una contraseña en texto.

`servicio.ServicioAutenticacion.autenticar(String,char[]):Sesion` comprueba PBKDF2WithHmacSHA256 real. `generarHash(char[])` usa 210000 iteraciones, sal aleatoria de 16 bytes y hash de 256 bits; formato `pbkdf2$iteraciones$salBase64$hashBase64`. Ambos métodos borran el array de contraseña recibido. `Sesion.close()` invalida la identidad. No existe autenticación simulada ni contraseña pública de ejemplo.

`servicio.ServicioGuardia(LlegadaDAO,Sesion,Clock)` carga la espera al construirse. Expone `registrarLlegada(Paciente,String,NivelTriaje,boolean):Llegada`, `reclasificar(String,NivelTriaje,String):void`, `llamarSiguiente():Llegada`, `finalizarAtencion(long,int,String,String,String):void`, `consultarEspera():Llegada[]`, `reconstruirEspera():void` y `estaSincronizada():boolean`. Autoriza con la sesión; el médico de una operación procede de la identidad autenticada, no de un campo libre de entrada.

`controlador.ControladorGuardia(ServicioGuardia)` constituye la frontera no gráfica: recibe texto, convierte fecha/nivel/IDs, valida y devuelve mensajes españoles. Métodos: `registrarLlegada(ci,nombre,nacimiento,sexo,direccion,telefono,motivo,nivel,embarazada)`, `reclasificar(ci,nivel,motivo)`, `llamarSiguiente()`, `finalizarAtencion(numero,diagnostico,tratamiento,destino,presuntivo)`, `consultarEspera()` y `actualizarEspera()`. No accede a SQL ni a enlaces.

### Secuencia implementada que debe reflejar EA

Participantes: Enfermera -> ControladorGuardia -> ServicioGuardia -> Sesion / ColaPrioridad -> LlegadaDAO (interface) / LlegadaJdbcDAO -> PostgreSQL.

1. `ControladorGuardia.reclasificar(ci,nivel,motivo)` convierte nivel y normaliza CI; si el nivel es inválido devuelve “Error: Seleccione ROJO, AMARILLO o VERDE”.
2. `ServicioGuardia.reclasificar` exige sesión ENFERMERA y espera sincronizada; valida CI y motivo; busca llegada en la cola y valida aumento estricto antes de persistir.
3. `LlegadaJdbcDAO.reclasificarPersistida` valida de nuevo y actualiza llegada e historial en una sola transacción. La versión anterior y el estado protegen de un cambio concurrente.
4. Tras éxito confirmado, el servicio llama `cargarEnEspera`, crea una ColaPrioridad nueva e invoca `insertar` para cada fila. Solo sustituye la cola anterior al terminar la carga completa. Esta reconstrucción conserva la comparación única y absorbe cambios de otros puestos.
5. El controlador devuelve “Llegada reclasificada. La espera está actualizada”. El llamador puede ejecutar `consultarEspera` para obtener el orden textual. La animación es futura.
6. Si falla la persistencia, el servicio intenta recuperar la espera y devuelve error con indicación de verificar antes de repetir: una SQLException durante COMMIT no acredita por sí sola un rollback.
7. Si el DAO confirma, pero falla la carga posterior, se lanza `OperacionConfirmadaException`: “La operación se guardó, pero no se pudo actualizar la espera”. Se bloquean nuevas mutaciones/consultas hasta que `reconstruirEspera` termine correctamente. No se comunica falsamente que no hubo cambios.

El mismo esquema confirmar->recargar se aplica a registro, llamada y cierre. La cola local sirve como instantánea; la llamada al siguiente se resuelve en BD. No se implementa sincronización visual periódica ni se acredita rendimiento bajo múltiples puestos.

### Pruebas añadidas de esta fase

Ejecución del 23/11/2026: `mvn -B '-Dtest=ServicioGuardiaTest,ServicioAutenticacionTest,ControladorGuardiaTest' test` produjo BUILD SUCCESS, **23 pruebas, 0 fallos, 0 errores, 0 omitidas**: 13 de servicio, 5 de autenticación y 5 del controlador. Cubren CP02/03/06/09/10/11/12/13, datos de entrada, carga inicial ordenada, ID generado, llamada decidida por DAO y cierre con presuntivo. La prueba del controlador atraviesa controlador, servicio, contrato de persistencia y cola usando un doble de DAO; no se presenta como prueba PostgreSQL real.

La suite de cola se amplió a 15 pruebas. Las pruebas JDBC y PostgreSQL se encuentran bajo responsabilidad de integración de datos y disponen de sus propios informes. Los 23 anteriores no incluyen ni sustituyen esa evidencia. Siguen pendientes GUI/animación, alertas en pantalla y reporte visual; la usuaria confirmó que los pacientes pendientes continúan en espera a las 07:00 conservando su hora original.





## Organización actual del código

El proyecto usa los directorios estándar de Maven. El código se organiza en cinco paquetes bajo `src/main/java/cu/policlinico/` (modelo, estructuras, datos, servicio e interfaz). Las pruebas están en `src/test/java/` y los recursos JavaFX en `src/main/resources/vistas/`. Los SQL están en `db/` y el modelo editable en [ea/Guardia_IS2.eap](../ea/Guardia_IS2.eap). Las secciones anteriores describen etapas históricas. Los [documentos de la entrega](../README.md#documentación) reflejan la organización final.

## Adaptación a LinkedList.pdf

Por petición de la usuaria, la estructura actual usa `IList<E>`, `LinkedList<E>` y `Node<E>`, en el paquete `cu.policlinico.estructuras`. `Node` sustituye a `NodoEspera`. `ColaPrioridad` contiene una `LinkedList<Llegada>` privada y calcula el índice ordenado antes de llamar a add(llegada,index); al reclasificar valida antes de remove y reinserta conservando la hora. La lista mantiene first y size; el nodo mantiene info y next. Esta descripción sustituye los campos frente/cantidad y la manipulación directa de NodoEspera de la versión anterior. La interfaz del PDF se llama List; aquí se denomina IList conforme a la petición. Se corrigió clear para reiniciar también size. Se añadió getFirst con visibilidad interna para recorrer nodos en O(n). La API pública de ColaPrioridad conserva sus nombres y sus reglas. Se ejecutaron 47 pruebas con PostgreSQL temporal: cero fallos, errores u omitidas.

## Integración JavaFX con PostgreSQL

GuardiaFx carga las vistas FXML y utiliza ServicioAutenticacion y ServicioGuardia para ejecutar las acciones del rol. Enfermería consulta una ficha por carné, registra y reclasifica. Tras una reclasificación confirmada, consulta la espera reconstruida y desplaza la tarjeta. El temporizador local actualiza esperas y alertas. El botón Actualizar vuelve a consultar PostgreSQL.

Medicina puede consultar sus atenciones abiertas y elegir cuál cerrar si tiene varias antiguas. La interfaz pide confirmación antes de descartar un formulario sin guardar al cambiar de atención. El llamado verifica las atenciones abiertas bajo el bloqueo transaccional existente. Un diagnóstico nuevo se guarda en la misma transacción que finaliza la atención. Dirección ejecuta las consultas Q01 a Q05, Q07 y Q08 por guardia de llegada. La Q06 describe las alertas que calcula la sala.

Las consultas JDBC son secuenciales, con tiempos límite y sin hilos propios. El modelo Guardia_IS2.eap incluye GuardiaFx en el diagrama de diseño y en la secuencia de reclasificación. La evidencia de ejecución está en VERIFICACION_POSTGRESQL.md.
