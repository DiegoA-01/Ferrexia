-- Spec 061: un pago de suscripción puede cubrir hasta 120 meses (10 años), para pagos adelantados.
-- La columna es TINYINT (hasta 127), así que solo cambia el tope del CHECK.
ALTER TABLE pago_suscripcion DROP CHECK chk_pago_susc_meses;
ALTER TABLE pago_suscripcion ADD CONSTRAINT chk_pago_susc_meses CHECK (meses BETWEEN 1 AND 120);
