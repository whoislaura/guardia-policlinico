-- Modelo propuesto para PostgreSQL. Ejecutar en una base de datos vacía.
BEGIN;
CREATE TABLE paciente (
 ci char(11) PRIMARY KEY, nombre varchar(100) NOT NULL CHECK (btrim(nombre) <> ''),
 fecha_nacimiento date NOT NULL, sexo char(1) NOT NULL,
 direccion text NOT NULL CHECK (btrim(direccion) <> ''), telefono varchar(20) NOT NULL CHECK (btrim(telefono) <> '')
);
CREATE TABLE medico (
 codigo varchar(10) PRIMARY KEY, nombre varchar(100) NOT NULL,
 especialidad varchar(100) NOT NULL, registro_profesional varchar(50) NOT NULL UNIQUE
);
CREATE TABLE nivel_triaje (
 codigo varchar(10) PRIMARY KEY, descripcion text NOT NULL,
 orden smallint NOT NULL UNIQUE, espera_max_min integer CHECK (espera_max_min > 0),
 CHECK ((codigo='ROJO' AND orden=1 AND espera_max_min IS NULL)
 OR (codigo='AMARILLO' AND orden=2 AND espera_max_min IS NOT NULL AND espera_max_min=30)
 OR (codigo='VERDE' AND orden=3 AND espera_max_min IS NOT NULL AND espera_max_min=120))
);
CREATE TABLE estado_llegada (codigo varchar(15) PRIMARY KEY, descripcion text NOT NULL);
CREATE TABLE destino_paciente (codigo varchar(15) PRIMARY KEY, descripcion text NOT NULL);
CREATE TABLE diagnostico (
 id_diagnostico integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 nombre varchar(120) NOT NULL UNIQUE CHECK (btrim(nombre) <> '')
);
CREATE TABLE guardia (
 inicio timestamp PRIMARY KEY,
 fin timestamp NOT NULL,
 CHECK (inicio::time = time '07:00' AND fin = inicio + interval '1 day')
);
CREATE TABLE usuario (
 id_usuario integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 nombre_usuario varchar(60) NOT NULL UNIQUE CHECK (btrim(nombre_usuario) <> ''),
 hash_contrasena text NOT NULL CHECK (btrim(hash_contrasena) <> ''),
 rol varchar(15) NOT NULL CHECK (rol IN ('ENFERMERA','MEDICO','DIRECTOR')),
 activo boolean NOT NULL DEFAULT true,
 codigo_medico varchar(10) UNIQUE REFERENCES medico(codigo),
 CHECK ((rol = 'MEDICO' AND codigo_medico IS NOT NULL) OR (rol <> 'MEDICO' AND codigo_medico IS NULL))
);
CREATE TABLE llegada (
 id_llegada integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 ci char(11) NOT NULL REFERENCES paciente(ci),
 fecha_hora_llegada timestamp NOT NULL,
 motivo_consulta text NOT NULL CHECK (btrim(motivo_consulta) <> ''),
 nivel_triaje varchar(10) NOT NULL REFERENCES nivel_triaje(codigo),
 embarazada boolean NOT NULL,
 estado varchar(15) NOT NULL REFERENCES estado_llegada(codigo),
 inicio_guardia timestamp NOT NULL REFERENCES guardia(inicio),
 CHECK (fecha_hora_llegada >= inicio_guardia AND fecha_hora_llegada < inicio_guardia + interval '1 day')
);
CREATE UNIQUE INDEX una_llegada_en_espera_por_paciente ON llegada(ci) WHERE estado = 'EN_ESPERA';
CREATE TABLE reclasificacion (
 id_reclasificacion integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 id_llegada integer NOT NULL REFERENCES llegada(id_llegada),
 nivel_anterior varchar(10) NOT NULL REFERENCES nivel_triaje(codigo),
 nivel_nuevo varchar(10) NOT NULL REFERENCES nivel_triaje(codigo),
 fecha_hora timestamp NOT NULL, motivo text NOT NULL CHECK (btrim(motivo) <> ''),
 CHECK ((nivel_anterior='VERDE' AND nivel_nuevo IN ('AMARILLO','ROJO'))
     OR (nivel_anterior='AMARILLO' AND nivel_nuevo='ROJO'))
);
CREATE TABLE atencion (
 id_atencion integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 id_llegada integer NOT NULL UNIQUE REFERENCES llegada(id_llegada),
 codigo_medico varchar(10) NOT NULL REFERENCES medico(codigo),
 hora_inicio timestamp NOT NULL, hora_fin timestamp,
 id_diagnostico integer REFERENCES diagnostico(id_diagnostico),
 tratamiento text, destino varchar(15) REFERENCES destino_paciente(codigo),
 diagnostico_presuntivo text,
 CHECK (hora_fin IS NULL OR hora_fin >= hora_inicio),
 CHECK ((hora_fin IS NULL AND id_diagnostico IS NULL AND tratamiento IS NULL AND destino IS NULL AND diagnostico_presuntivo IS NULL)
     OR (hora_fin IS NOT NULL AND id_diagnostico IS NOT NULL AND tratamiento IS NOT NULL AND btrim(tratamiento) <> '' AND destino IS NOT NULL)),
 CHECK (destino IS DISTINCT FROM 'REMISION' OR (diagnostico_presuntivo IS NOT NULL AND btrim(diagnostico_presuntivo) <> ''))
);
INSERT INTO nivel_triaje VALUES ('ROJO','Atención inmediata',1,NULL),('AMARILLO','Urgente',2,30),('VERDE','Puede esperar',3,120);
INSERT INTO estado_llegada VALUES ('EN_ESPERA','En espera'),('EN_ATENCION','En atención'),('ATENDIDO','Atendido');
INSERT INTO destino_paciente VALUES ('ALTA','Alta'),('REMISION','Remisión al hospital'),('OBSERVACION','Ingreso en observación');
-- El nivel solo puede mejorar mientras la llegada espera.
CREATE FUNCTION validar_cambio_nivel() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.nivel_triaje IS DISTINCT FROM OLD.nivel_triaje THEN
  IF OLD.estado <> 'EN_ESPERA' OR NEW.estado <> 'EN_ESPERA'
     OR (SELECT orden FROM nivel_triaje WHERE codigo=NEW.nivel_triaje)
        >= (SELECT orden FROM nivel_triaje WHERE codigo=OLD.nivel_triaje) THEN
   RAISE EXCEPTION 'La reclasificación debe aumentar la prioridad de una llegada en espera';
  END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER cambio_nivel BEFORE UPDATE ON llegada FOR EACH ROW EXECUTE FUNCTION validar_cambio_nivel();
-- Se comprueba al confirmar: llegada y atención se guardan juntas.
CREATE FUNCTION validar_estado_atencion() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE id integer; l llegada%ROWTYPE; a atencion%ROWTYPE;
BEGIN
 IF TG_TABLE_NAME='llegada' THEN id=NEW.id_llegada; ELSE id=NEW.id_llegada; END IF;
 SELECT * INTO l FROM llegada WHERE id_llegada=id;
 SELECT * INTO a FROM atencion WHERE id_llegada=id;
 IF (l.estado='EN_ESPERA' AND a.id_atencion IS NOT NULL)
 OR (l.estado='EN_ATENCION' AND (a.id_atencion IS NULL OR a.hora_fin IS NOT NULL))
 OR (l.estado='ATENDIDO' AND (a.id_atencion IS NULL OR a.hora_fin IS NULL))
 OR (a.hora_inicio < l.fecha_hora_llegada) THEN
  RAISE EXCEPTION 'El estado de llegada y los datos de atención no son coherentes';
 END IF;
 RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER llegada_atencion AFTER INSERT OR UPDATE ON llegada DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validar_estado_atencion();
CREATE CONSTRAINT TRIGGER atencion_llegada AFTER INSERT OR UPDATE ON atencion DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validar_estado_atencion();
COMMIT;
