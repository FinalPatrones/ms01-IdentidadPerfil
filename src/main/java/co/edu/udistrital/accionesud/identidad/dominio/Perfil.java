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

    /** Estado mientras ms05 reintenta la cuenta con los datos corregidos (no es de Alpaca). */
    public static final String CORRECCION_ENVIADA = "CORRECCION_ENVIADA";
    public static final String RECHAZADA = "REJECTED";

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

    /** Motivo del rechazo de Alpaca; {@code null} si la cuenta no está rechazada. */
    @Column(name = "cuenta_broker_motivo", length = 500)
    private String cuentaBrokerMotivo;

    /** El rechazo no depende de los datos del usuario: lo corrige el equipo. */
    @Column(name = "cuenta_broker_interno", nullable = false)
    private boolean cuentaBrokerInterno;

    /** Campos del formulario de corrección que Alpaca objetó ({@code direccion.departamento}…). */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "perfil_cuenta_broker_campo", joinColumns = @JoinColumn(name = "usuario_id"))
    @Column(name = "campo")
    @SuppressWarnings("PMD.ImmutableField") // Hibernate la reemplaza por su PersistentSet al cargar.
    private Set<String> cuentaBrokerCampos = new TreeSet<>();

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
        return aplicarCuentaBroker(cuentaId, estado, RechazoBroker.NINGUNO, ocurridoEn, ahora);
    }

    /**
     * Igual, con el rechazo de Alpaca (E15 con {@code estado: REJECTED}). Un estado distinto
     * de rechazo limpia el motivo y los campos. Un rechazo no borra la referencia de una
     * cuenta que ya existía.
     */
    public boolean aplicarCuentaBroker(
            String cuentaId, String estado, RechazoBroker rechazo, Instant ocurridoEn, Instant ahora) {
        if (cuentaBrokerActualizadoEn != null && ocurridoEn.isBefore(cuentaBrokerActualizadoEn)) {
            return false;
        }
        if (cuentaId != null) {
            cuentaBrokerId = cuentaId;
        }
        cuentaBrokerEstado = estado;
        aplicarRechazo(rechazo);
        cuentaBrokerActualizadoEn = ocurridoEn;
        actualizadoEn = ahora;
        return true;
    }

    /** El usuario corrigió sus datos: queda en revisión hasta que ms05 informe el resultado. */
    public void marcarCorreccionEnviada(Instant ahora) {
        cuentaBrokerEstado = CORRECCION_ENVIADA;
        aplicarRechazo(RechazoBroker.NINGUNO);
        cuentaBrokerActualizadoEn = ahora;
        actualizadoEn = ahora;
    }

    private void aplicarRechazo(RechazoBroker rechazo) {
        cuentaBrokerMotivo = rechazo.motivo();
        cuentaBrokerInterno = rechazo.interno();
        cuentaBrokerCampos.clear();
        cuentaBrokerCampos.addAll(rechazo.campos());
    }

    /** Puede corregir los datos del bróker mientras Alpaca no le haya abierto la cuenta. */
    public boolean puedeCorregirDatosBroker() {
        return cuentaBrokerId == null;
    }

    public String getCuentaBrokerMotivo() {
        return cuentaBrokerMotivo;
    }

    public boolean isCuentaBrokerInterno() {
        return cuentaBrokerInterno;
    }

    public Set<String> getCuentaBrokerCampos() {
        return Collections.unmodifiableSet(cuentaBrokerCampos);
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

    /** Rechazo informado por ms05: motivo, campos objetados y si lo corrige el equipo. */
    public record RechazoBroker(String motivo, Set<String> campos, boolean interno) {

        public static final RechazoBroker NINGUNO = new RechazoBroker(null, Set.of(), false);

        public RechazoBroker {
            campos = Set.copyOf(campos);
        }
    }
}
