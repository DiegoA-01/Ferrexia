-- Spec 065 (D70 = a): un solo dueño. Toda empresa sin grupo recibe su grupo propio; su ADMIN_SISTEMA activo más
-- antiguo pasa a ser la cuenta de dueño (usuario_grupo) con su misma clave, y su usuario queda como el interno
-- vinculado (sin correo_login, clave inservible). Los grupos que ya tienen super administrador no cambian. Donde no
-- hay candidato no se inventa dueño (la consola lo agrega en Grupos).
-- Se detiene sin cambiar nada si un correo choca entre un usuario de empresa y una cuenta de dueño.
-- p_empresa: NULL = todas (así la llama Flyway); un id = solo esa empresa (lo usa la prueba de integración).

DROP PROCEDURE IF EXISTS sp_v81_un_solo_dueno;

DELIMITER //
CREATE PROCEDURE sp_v81_un_solo_dueno(IN p_empresa BIGINT)
BEGIN
    DECLARE v_correo  VARCHAR(150) DEFAULT NULL;
    DECLARE v_usuario BIGINT DEFAULT NULL;
    DECLARE v_cuenta  BIGINT DEFAULT NULL;
    DECLARE v_emp     BIGINT DEFAULT NULL;
    DECLARE v_mensaje VARCHAR(128);

    -- 1) El administrador que pasaría a dueño usa un correo que ya es de una cuenta de dueño
    SELECT LOWER(TRIM(u.correo)), u.id, u.empresa_id, g.id INTO v_correo, v_usuario, v_emp, v_cuenta
      FROM empresa e
      JOIN usuario u ON u.empresa_id = e.id
      JOIN usuario_grupo g ON g.correo = LOWER(TRIM(u.correo))
     WHERE e.grupo_id IS NULL AND (p_empresa IS NULL OR e.id = p_empresa)
       AND u.id = (SELECT MIN(a.id) FROM usuario a
                     JOIN usuario_rol ur ON ur.usuario_id = a.id
                     JOIN rol r ON r.id = ur.rol_id AND r.codigo = 'ADMIN_SISTEMA'
                    WHERE a.empresa_id = e.id AND a.activo = 1 AND a.proveedor_id IS NULL
                      AND NOT EXISTS (SELECT 1 FROM usuario_grupo_empresa v WHERE v.usuario_id = a.id))
     LIMIT 1;
    IF v_correo IS NOT NULL THEN
        SET v_mensaje = LEFT(CONCAT('V81: ', v_correo, ' (usuario ', v_usuario, ', empresa ', v_emp,
                                    ') ya es del dueno ', v_cuenta, '. Cambie un correo y reinicie'), 128);
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_mensaje;
    END IF;

    -- 2) Una cuenta de dueño (super administrador) usa un correo con el que ingresa un usuario de empresa
    SELECT g.correo, g.id, u.id, u.empresa_id INTO v_correo, v_cuenta, v_usuario, v_emp
      FROM usuario_grupo g
      JOIN usuario u ON u.correo_login = LOWER(g.correo)
     WHERE p_empresa IS NULL OR u.empresa_id = p_empresa
     LIMIT 1;
    IF v_correo IS NOT NULL THEN
        SET v_mensaje = LEFT(CONCAT('V81: ', v_correo, ' del dueno ', v_cuenta, ' lo usa el usuario ', v_usuario,
                                    ' (empresa ', v_emp, '). Cambie un correo y reinicie'), 128);
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_mensaje;
    END IF;

    -- 3) Migrar cada empresa sin grupo
    BEGIN
        DECLARE v_fin    INT DEFAULT 0;
        DECLARE v_e      BIGINT;
        DECLARE v_base   VARCHAR(150);
        DECLARE v_nombre VARCHAR(150);
        DECLARE v_n      INT;
        DECLARE v_grupo  BIGINT;
        DECLARE v_admin  BIGINT;
        DECLARE v_dueno  BIGINT;
        DECLARE c_empresas CURSOR FOR
            SELECT id FROM empresa WHERE grupo_id IS NULL AND (p_empresa IS NULL OR id = p_empresa) ORDER BY id;
        DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_fin = 1;

        OPEN c_empresas;
        empresas: LOOP
            FETCH c_empresas INTO v_e;
            IF v_fin = 1 THEN
                LEAVE empresas;
            END IF;
            -- nombre del grupo = nombre comercial sin espacios de más; si ya existe, con número (" 2", " 3"...)
            SET v_base = (SELECT LEFT(TRIM(REGEXP_REPLACE(COALESCE(NULLIF(TRIM(nombre_comercial), ''), razon_social),
                                                         '[[:space:]]+', ' ')), 150)
                            FROM empresa WHERE id = v_e);
            SET v_nombre = v_base;
            SET v_n = 1;
            WHILE EXISTS (SELECT 1 FROM grupo_empresa WHERE nombre = v_nombre) DO
                SET v_n = v_n + 1;
                SET v_nombre = CONCAT(LEFT(v_base, 150 - CHAR_LENGTH(CONCAT(' ', v_n))), ' ', v_n);
            END WHILE;
            INSERT INTO grupo_empresa (nombre, activo) VALUES (v_nombre, 1);
            SET v_grupo = LAST_INSERT_ID();
            UPDATE empresa SET grupo_id = v_grupo WHERE id = v_e;

            -- el ADMIN_SISTEMA activo más antiguo (menor id), sin vínculo, no proveedor
            SET v_admin = (SELECT MIN(a.id) FROM usuario a
                             JOIN usuario_rol ur ON ur.usuario_id = a.id
                             JOIN rol r ON r.id = ur.rol_id AND r.codigo = 'ADMIN_SISTEMA'
                            WHERE a.empresa_id = v_e AND a.activo = 1 AND a.proveedor_id IS NULL
                              AND NOT EXISTS (SELECT 1 FROM usuario_grupo_empresa v WHERE v.usuario_id = a.id));
            IF v_admin IS NOT NULL THEN
                INSERT INTO usuario_grupo (grupo_id, nombre, correo, hash_password, activo, version_sesion, mfa_secreto,
                                           mfa_activo, mfa_ultimo_paso, intentos_fallidos, bloqueado_hasta,
                                           ultimo_acceso, creado_en)
                SELECT v_grupo, LEFT(u.nombre_completo, 150), LOWER(TRIM(u.correo)), u.hash_password, 1, 0,
                       u.mfa_secreto, u.mfa_activo, u.mfa_ultimo_paso, u.intentos_fallidos, u.bloqueado_hasta,
                       u.ultimo_acceso, u.creado_en
                  FROM usuario u WHERE u.id = v_admin;
                SET v_dueno = LAST_INSERT_ID();
                INSERT INTO usuario_grupo_empresa (usuario_grupo_id, empresa_id, usuario_id) VALUES (v_dueno, v_e, v_admin);
                UPDATE usuario
                   SET correo_login = NULL, hash_password = '!sin-clave-v81', version_sesion = version_sesion + 1,
                       mfa_secreto = NULL, mfa_activo = 0, mfa_ultimo_paso = NULL, intentos_fallidos = 0,
                       bloqueado_hasta = NULL
                 WHERE id = v_admin;
                UPDATE refresh_token SET revocado_en = NOW() WHERE usuario_id = v_admin AND revocado_en IS NULL;
            END IF;
        END LOOP;
        CLOSE c_empresas;
    END;
END//
DELIMITER ;

CALL sp_v81_un_solo_dueno(NULL);
DROP PROCEDURE sp_v81_un_solo_dueno;
