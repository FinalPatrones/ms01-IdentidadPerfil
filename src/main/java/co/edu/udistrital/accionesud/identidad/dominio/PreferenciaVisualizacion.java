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

/** Cómo se ve el portafolio (HU-15 · RF-26). Sin fila rigen los valores predeterminados. */
@Entity
@Table(name = "preferencia_visualizacion")
public class PreferenciaVisualizacion {

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_vista", nullable = false)
    private TipoVista tipoVista;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrdenPortafolio orden;

    @Column(name = "ocultar_menor_peso", nullable = false)
    private boolean ocultarMenorPeso;

    @Column(name = "umbral_peso_pct")
    private BigDecimal umbralPesoPct;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Requerido por JPA. */
    protected PreferenciaVisualizacion() {
    }

    public PreferenciaVisualizacion(UUID usuarioId) {
        this.usuarioId = usuarioId;
    }

    /** Los valores ya vienen validados (umbral solo si se ocultan activos). */
    public void actualizar(Valores valores, Instant ahora) {
        tipoVista = valores.tipoVista();
        orden = valores.orden();
        ocultarMenorPeso = valores.ocultarMenorPeso();
        umbralPesoPct = valores.umbralPesoPct();
        actualizadoEn = ahora;
    }

    public Valores valores() {
        return new Valores(tipoVista, orden, ocultarMenorPeso, umbralPesoPct);
    }

    /** Vista, orden y ocultamiento de los activos de menor peso. */
    public record Valores(TipoVista tipoVista, OrdenPortafolio orden, boolean ocultarMenorPeso,
            BigDecimal umbralPesoPct) {

        public static final Valores PREDETERMINADOS = new Valores(TipoVista.GRAFICO, OrdenPortafolio.PESO, false, null);
    }
}
