-- Sustituir la fecha de guardia por el parámetro de la interfaz.
-- Q01: llegadas por nivel actual, incluyendo niveles sin llegadas.
SELECT n.codigo, count(l.id_llegada) AS llegadas
FROM nivel_triaje n LEFT JOIN llegada l ON l.nivel_triaje=n.codigo AND l.inicio_guardia=timestamp '2026-11-23 07:00'
GROUP BY n.codigo,n.orden ORDER BY n.orden;

-- Q02: atenciones finalizadas por diagnóstico.
SELECT d.nombre, count(*) AS atenciones FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
JOIN diagnostico d ON d.id_diagnostico=a.id_diagnostico
WHERE l.inicio_guardia=timestamp '2026-11-23 07:00' AND a.hora_fin IS NOT NULL GROUP BY d.nombre ORDER BY d.nombre;

-- Q03: atenciones finalizadas por destino.
SELECT a.destino, count(*) AS atenciones FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
WHERE l.inicio_guardia=timestamp '2026-11-23 07:00' AND a.hora_fin IS NOT NULL GROUP BY a.destino ORDER BY a.destino;

-- Q04: llegadas por estado.
SELECT e.codigo, count(l.id_llegada) AS llegadas FROM estado_llegada e LEFT JOIN llegada l
ON l.estado=e.codigo AND l.inicio_guardia=timestamp '2026-11-23 07:00' GROUP BY e.codigo ORDER BY e.codigo;

-- Q05: espera en minutos, por nivel actual, de atenciones iniciadas.
SELECT l.nivel_triaje, avg(extract(epoch FROM (a.hora_inicio-l.fecha_hora_llegada))/60) AS promedio_min,
max(extract(epoch FROM (a.hora_inicio-l.fecha_hora_llegada))/60) AS maximo_min
FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
WHERE l.inicio_guardia=timestamp '2026-11-23 07:00' GROUP BY l.nivel_triaje ORDER BY l.nivel_triaje;

-- Q06: alertas de todas las guardias, con tiempo original de llegada.
SELECT l.id_llegada,l.ci,l.nivel_triaje,l.fecha_hora_llegada,
       localtimestamp-l.fecha_hora_llegada AS tiempo_espera
FROM llegada l JOIN nivel_triaje n ON n.codigo=l.nivel_triaje JOIN paciente p ON p.ci=l.ci
WHERE l.estado='EN_ESPERA' AND n.espera_max_min IS NOT NULL
  AND localtimestamp-l.fecha_hora_llegada > n.espera_max_min * interval '1 minute'
ORDER BY n.orden, (l.embarazada OR age(l.fecha_hora_llegada::date,p.fecha_nacimiento) >= interval '76 years') DESC,
 l.fecha_hora_llegada,l.id_llegada;

-- Q07: destinos por nivel de triaje actual.
SELECT l.nivel_triaje,a.destino,count(*) AS atenciones
FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
WHERE l.inicio_guardia=timestamp '2026-11-23 07:00' AND a.hora_fin IS NOT NULL
GROUP BY l.nivel_triaje,a.destino ORDER BY l.nivel_triaje,a.destino;

-- Q08: diagnósticos por nivel de triaje actual.
SELECT l.nivel_triaje,d.nombre,count(*) AS atenciones
FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada JOIN diagnostico d ON d.id_diagnostico=a.id_diagnostico
WHERE l.inicio_guardia=timestamp '2026-11-23 07:00' AND a.hora_fin IS NOT NULL
GROUP BY l.nivel_triaje,d.nombre ORDER BY l.nivel_triaje,d.nombre;
