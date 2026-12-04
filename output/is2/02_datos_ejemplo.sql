-- Cargar después de 01_creacion.sql. El ejemplo termina tras reclasificar L2.
BEGIN;
INSERT INTO guardia VALUES ('2026-11-23 07:00','2026-11-24 07:00');
INSERT INTO paciente VALUES
 ('00000000001','Paciente Verde Uno','1990-01-01','F','Dirección de prueba','5550000'),
 ('00000000002','Paciente Verde Dos','1991-01-01','M','Dirección de prueba','5550000'),
 ('00000000003','Paciente Amarillo','1992-01-01','M','Dirección de prueba','5550000'),
 ('00000000004','Paciente Embarazada','1993-01-01','F','Dirección de prueba','5550000');
INSERT INTO medico VALUES ('M01','Médico de ejemplo','Medicina general','RP001');
INSERT INTO llegada(ci,fecha_hora_llegada,motivo_consulta,nivel_triaje,embarazada,estado,inicio_guardia) VALUES
 ('00000000001','2026-11-23 08:00','Consulta','VERDE',false,'EN_ESPERA','2026-11-23 07:00'),
 ('00000000002','2026-11-23 08:05','Dificultad respiratoria','VERDE',false,'EN_ESPERA','2026-11-23 07:00'),
 ('00000000003','2026-11-23 08:10','Consulta urgente','AMARILLO',false,'EN_ESPERA','2026-11-23 07:00'),
 ('00000000004','2026-11-23 08:15','Consulta urgente','AMARILLO',true,'EN_ESPERA','2026-11-23 07:00');
INSERT INTO reclasificacion(id_llegada,nivel_anterior,nivel_nuevo,fecha_hora,motivo)
 SELECT id_llegada,'VERDE','ROJO','2026-11-23 08:20','Empeoramiento' FROM llegada WHERE ci='00000000002';
UPDATE llegada SET nivel_triaje='ROJO' WHERE ci='00000000002' AND estado='EN_ESPERA';
-- Dos consultas concluidas permiten comprobar reportes por diagnóstico y destino
-- sin modificar los cuatro pacientes que forman la espera del ejemplo.
INSERT INTO paciente VALUES
 ('00000000005','Paciente atendido uno','1985-01-01','F','Dirección de prueba','5550000'),
 ('00000000006','Paciente atendido dos','1986-01-01','M','Dirección de prueba','5550000');
INSERT INTO llegada(ci,fecha_hora_llegada,motivo_consulta,nivel_triaje,embarazada,estado,inicio_guardia) VALUES
 ('00000000005','2026-11-23 07:05','Fiebre','AMARILLO',false,'ATENDIDO','2026-11-23 07:00'),
 ('00000000006','2026-11-23 07:15','Dolor','VERDE',false,'ATENDIDO','2026-11-23 07:00');
INSERT INTO diagnostico(nombre) VALUES ('Fiebre'),('Dolor abdominal');
INSERT INTO atencion(id_llegada,codigo_medico,hora_inicio,hora_fin,id_diagnostico,tratamiento,destino,diagnostico_presuntivo)
SELECT l.id_llegada,'M01','2026-11-23 07:10','2026-11-23 07:20',d.id_diagnostico,'Tratamiento de ejemplo','ALTA',NULL
FROM llegada l CROSS JOIN diagnostico d WHERE l.ci='00000000005' AND d.nombre='Fiebre';
INSERT INTO atencion(id_llegada,codigo_medico,hora_inicio,hora_fin,id_diagnostico,tratamiento,destino,diagnostico_presuntivo)
SELECT l.id_llegada,'M01','2026-11-23 07:25','2026-11-23 07:35',d.id_diagnostico,'Tratamiento de ejemplo','REMISION','Posible apendicitis'
FROM llegada l CROSS JOIN diagnostico d WHERE l.ci='00000000006' AND d.nombre='Dolor abdominal';
COMMIT;
