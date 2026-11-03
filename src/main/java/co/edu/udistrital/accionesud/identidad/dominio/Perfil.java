package co.edu.udistrital.accionesud.identidad.dominio;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Perfil 1:1 con el usuario: nivel declarado e intereses (mercados y sectores,
 * códigos de ms02 sin FK física). {@code premium_hasta} y
 * {@code cuenta_broker_estado} los llenan los eventos de ms11 y ms05.
 */
@Entity
@Table(name = "perfil")
public class Perfil {

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "nivel_codigo", nullable = false)
    private NivelExperiencia nivel;

    @Column(name = "premium_hasta")
    private Instant premiumHasta;

    @Column(name = "premium_actualizado_en")
    private Instant premiumActualizadoEn;

    @Column(name = "cuenta_broker_estado")
    private String cuentaBrokerEstado;

    @Column(name = "cuenta_broker_id")
    private String cuentaBrokerId;

    @Column(name = "cuenta_broker_actualizado_en")
    private Instant cuentaBrokerActualizadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "interes_mercado", joinColumns = @JoinColumn(name = "usuario_id"))
    @Column(name = "mercado_codigo")
    private Set<String> interesesMercado = new TreeSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "interes_sector", joinColumns = @JoinColumn(name = "usuario_id"))
    @Column(name = "sector_codigo")
    private Set<String> interesesSector = new TreeSet<>();

    /** Requerido por JPA. */
    protected Perfil() {
    }

    public Perfil(UUID usuarioId, NivelExperiencia nivel, Set<String> interesesMercado, Set<String> interesesSector,
            Instant ahora) {
        this.usuarioId = usuarioId;
        this.nivel = nivel;
        this.interesesMercado = new TreeSet<>(interesesMercado);
        this.interesesSector = new TreeSet<>(interesesSector);
        this.actualizadoEn = ahora;
    }

    public void cambiarNivel(NivelExperiencia nuevo, Instant ahora) {
        nivel = nuevo;
        actualizadoEn = ahora;
    }

    public void reemplazarIntereses(Set<String> mercados, Set<String> sectores, Instant ahora) {
        interesesMercado.clear();
        interesesMercado.addAll(mercados);
        interesesSector.clear();
        interesesSector.addAll(sectores);
        actualizadoEn = ahora;
    }

    /**
     * Proyección de SuscripcionActivada/Cancelada (ms11). Descarta un evento más
     * viejo que el último aplicado (no se garantiza el orden entre eventos).
     *
     * @return falso si el evento era viejo y no cambió nada
     */
    public boolean aplicarPremium(Instant hasta, Instant ocurridoEn, Instant ahora) {
        if (premiumActualizadoEn != null && ocurridoEn.isBefore(premiumActualizadoEn)) {
            return false;
        }
        premiumHasta = hasta;
        premiumActualizadoEn = ocurridoEn;
        actualizadoEn = ahora;
        return true;
    }

    /** Proyección de CuentaBrokerCreada (ms05), con el mismo descarte de eventos viejos. */
    public boolean aplicarCuentaBroker(String cuentaId, String estado, Instant ocurridoEn, Instant ahora) {
        if (cuentaBrokerActualizadoEn != null && ocurridoEn.isBefore(cuentaBrokerActualizadoEn)) {
            return false;
        }
        cuentaBrokerId = cuentaId;
        cuentaBrokerEstado = estado;
        cuentaBrokerActualizadoEn = ocurridoEn;
        actualizadoEn = ahora;
        return true;
    }

    public boolean esPremium(Instant ahora) {
        return premiumHasta != null && premiumHasta.isAfter(ahora);
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public NivelExperiencia getNivel() {
        return nivel;
    }

    public Instant getPremiumHasta() {
        return premiumHasta;
    }

    public String getCuentaBrokerEstado() {
        return cuentaBrokerEstado;
    }

    public String getCuentaBrokerId() {
        return cuentaBrokerId;
    }

    public Set<String> getInteresesMercado() {
        return Collections.unmodifiableSet(interesesMercado);
    }

    public Set<String> getInteresesSector() {
        return Collections.unmodifiableSet(interesesSector);
    }
}
