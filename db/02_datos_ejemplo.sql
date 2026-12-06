-- Cargar después de 01_creacion.sql. El ejemplo termina tras reclasificar L2.
BEGIN;

CREATE TABLE espera_demo (
 id_llegada integer PRIMARY KEY REFERENCES llegada(id_llegada) ON DELETE CASCADE,
 minutos_iniciales integer NOT NULL CHECK (minutos_iniciales > 0)
);

-- La referencia fija es opcional y permite ejecutar las pruebas con fechas predecibles.
CREATE TEMP TABLE demo_llegadas ON COMMIT DROP AS
WITH reloj AS (
 SELECT COALESCE(NULLIF(current_setting('policlinico.demo_referencia', true), '')::timestamp,
                 CURRENT_TIMESTAMP AT TIME ZONE 'America/Havana') AS hora_carga
), fechadas AS (
 SELECT ci, motivo, nivel, embarazada, estado, hora_carga,
        hora_carga - antiguedad AS fecha_hora_llegada
 FROM reloj CROSS JOIN (VALUES
  ('00000000001', interval '20 minutes', 'Consulta', 'VERDE', false, 'EN_ESPERA'),
  ('00000000002', interval '15 minutes', 'Dificultad respiratoria', 'VERDE', false, 'EN_ESPERA'),
  ('00000000003', interval '10 minutes', 'Consulta urgente', 'AMARILLO', false, 'EN_ESPERA'),
  ('00000000004', interval '5 minutes', 'Consulta urgente', 'AMARILLO', true, 'EN_ESPERA'),
  ('00000000005', interval '75 minutes', 'Fiebre', 'AMARILLO', false, 'ATENDIDO'),
  ('00000000006', interval '65 minutes', 'Dolor', 'VERDE', false, 'ATENDIDO')
 ) AS datos(ci, antiguedad, motivo, nivel, embarazada, estado)
)
SELECT fechadas.*,
       date_trunc('day', fecha_hora_llegada - interval '7 hours') + interval '7 hours' AS inicio_guardia
FROM fechadas;

INSERT INTO guardia (inicio, fin)
SELECT DISTINCT inicio_guardia, inicio_guardia + interval '1 day' FROM demo_llegadas;

INSERT INTO paciente VALUES
 ('00000000001','Clara Mendoza','1990-01-01','F','Dirección de prueba','5550000'),
 ('00000000002','Mateo Cabrera','1991-01-01','M','Dirección de prueba','5550000'),
 ('00000000003','Elena Suárez','1992-01-01','M','Dirección de prueba','5550000'),
 ('00000000004','Lucía Valdés','1993-01-01','F','Dirección de prueba','5550000'),
 ('00000000005','Beatriz Ferrer','1985-01-01','F','Dirección de prueba','5550000'),
 ('00000000006','Daniel Acosta','1986-01-01','M','Dirección de prueba','5550000');
INSERT INTO medico VALUES ('M01','Médico de ejemplo','Medicina general','RP001');
-- Cuentas activas para una base de demostración. La clave pública está en el README.
INSERT INTO usuario (nombre_usuario, hash_contrasena, rol, codigo_medico) VALUES
 ('demo_enfermeria','pbkdf2$210000$NuBV4b94idJdCVeNAkX44Q==$jM00539D57urdWpPYmmApAwq1KehP8S7HwSYM22YpqY=','ENFERMERA',NULL),
 ('demo_medico','pbkdf2$210000$8GQL0kdp9PGyBtV4f1y9rA==$8XnjA50BQQSkYwdOr++gmHhLVSRNFB4ZDz+rJTu+DDQ=','MEDICO','M01'),
 ('demo_direccion','pbkdf2$210000$0EbYWQRlgO6M1vixEUfv5A==$8TidZQ/y9ND+QiJm5x5SWLHIWSApETcV3DqtRgbbxXQ=','DIRECTOR',NULL);

INSERT INTO llegada (ci, fecha_hora_llegada, motivo_consulta, nivel_triaje, embarazada, estado, inicio_guardia)
SELECT ci, fecha_hora_llegada, motivo, nivel, embarazada, estado, inicio_guardia
FROM demo_llegadas
ORDER BY ci;

-- Solo las llegadas precargadas tendrán un contador visual que empieza al abrir JavaFX.
INSERT INTO espera_demo (id_llegada, minutos_iniciales)
SELECT l.id_llegada, (extract(epoch FROM (d.hora_carga - d.fecha_hora_llegada)) / 60)::integer
FROM demo_llegadas d JOIN llegada l ON l.ci = d.ci
WHERE d.estado = 'EN_ESPERA';

INSERT INTO reclasificacion (id_llegada, nivel_anterior, nivel_nuevo, fecha_hora, motivo)
SELECT l.id_llegada, 'VERDE', 'ROJO', muestra.hora_carga, 'Empeoramiento'
FROM llegada l JOIN demo_llegadas muestra ON muestra.ci = l.ci
WHERE l.ci = '00000000002';
UPDATE llegada SET nivel_triaje = 'ROJO' WHERE ci = '00000000002' AND estado = 'EN_ESPERA';

-- Atenciones concluidas para los reportes de diagnóstico y destino.
INSERT INTO diagnostico(nombre) VALUES ('Fiebre'), ('Dolor abdominal');
INSERT INTO atencion (id_llegada, codigo_medico, hora_inicio, hora_fin, id_diagnostico, tratamiento, destino, diagnostico_presuntivo)
SELECT l.id_llegada, 'M01', l.fecha_hora_llegada + datos.demora, l.fecha_hora_llegada + datos.fin,
       d.id_diagnostico, 'Tratamiento de ejemplo', datos.destino, datos.presuntivo
FROM (VALUES
 ('00000000005', interval '5 minutes', interval '15 minutes', 'Fiebre', 'ALTA', NULL),
 ('00000000006', interval '10 minutes', interval '20 minutes', 'Dolor abdominal', 'REMISION', 'Posible apendicitis')
) AS datos(ci, demora, fin, diagnostico, destino, presuntivo)
JOIN llegada l ON l.ci = datos.ci
JOIN diagnostico d ON d.nombre = datos.diagnostico;
COMMIT;

SELECT inicio_guardia::date AS fecha_guardia_demo,
       count(*) FILTER (WHERE estado = 'EN_ESPERA') AS llegadas_en_espera,
       count(*) FILTER (WHERE estado = 'ATENDIDO') AS atenciones_finalizadas
FROM llegada
GROUP BY inicio_guardia
ORDER BY inicio_guardia;
