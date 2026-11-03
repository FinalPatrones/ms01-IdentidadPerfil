package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Tipo de orden por defecto, límite diario y doble autorización (HU-14 · RF-26).
 * Los consulta ms04 por {@code GET /interno/usuarios/{id}/preferencias/operaciones}.
 */
@Entity
@Table(name = "preferencia_operacion")
public class PreferenciaOperacion {

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_orden_defecto", nullable = false)
    private TipoOrden tipoOrdenDefecto;

    @Column(name = "limite_diario_usd")
    private BigDecimal limiteDiarioUsd;

    @Column(name = "doble_autorizacion", nullable = false)
    private boolean dobleAutorizacion;

    @Column(name = "umbral_doble_aut_usd")
    private BigDecimal umbralDobleAutUsd;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Requerido por JPA. */
    protected PreferenciaOperacion() {
    }

    public PreferenciaOperacion(UUID usuarioId) {
        this.usuarioId = usuarioId;
    }

    public void actualizar(Valores valores, Instant ahora) {
        tipoOrdenDefecto = valores.tipoOrdenDefecto();
        limiteDiarioUsd = valores.limiteDiarioUsd();
        dobleAutorizacion = valores.dobleAutorizacion();
        umbralDobleAutUsd = valores.umbralDobleAutUsd();
        actualizadoEn = ahora;
    }

    public Valores valores() {
        return new Valores(tipoOrdenDefecto, limiteDiarioUsd, dobleAutorizacion, umbralDobleAutUsd);
    }

    /** Montos en USD; {@code null} = sin límite o sin umbral. */
    public record Valores(TipoOrden tipoOrdenDefecto, BigDecimal limiteDiarioUsd, boolean dobleAutorizacion,
            BigDecimal umbralDobleAutUsd) {

        public static final Valores PREDETERMINADOS = new Valores(TipoOrden.MERCADO, null, false, null);
    }
}
