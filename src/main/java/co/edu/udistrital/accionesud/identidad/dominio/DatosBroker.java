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
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.SecondaryTable;
import jakarta.persistence.SecondaryTables;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Datos que exige el bróker para abrir la cuenta: identificación, dirección,
 * declaraciones y origen de los fondos. Son cuatro tablas en 3FN, todas 1:1 con
 * el usuario salvo el origen de fondos. Nunca viajan en eventos ni van a los
 * logs: ms05 los pide por {@code GET /interno/usuarios/{id}/datos-broker}.
 */
@Entity
@Table(name = "usuario_identificacion")
@SecondaryTables({
    @SecondaryTable(name = "usuario_direccion", pkJoinColumns = @PrimaryKeyJoinColumn(name = "usuario_id")),
    @SecondaryTable(name = "usuario_declaraciones", pkJoinColumns = @PrimaryKeyJoinColumn(name = "usuario_id"))
})
public class DatosBroker {

    private static final String TABLA_DIRECCION = "usuario_direccion";
    private static final String TABLA_DECLARACIONES = "usuario_declaraciones";

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false)
    private TipoDocumento tipoDocumento;

    /** AES-256-GCM en base64 (cifrado.CifradoDocumento); nunca en claro en db01. */
    @Column(name = "numero_documento_cifrado", nullable = false)
    private String numeroDocumentoCifrado;

    /** HMAC del tipo y el número: hace cumplir "un documento, una cuenta". */
    @Column(name = "huella_documento", nullable = false)
    private String huellaDocumento;

    @Column(name = "fecha_nacimiento", nullable = false)
    private LocalDate fechaNacimiento;

    @Column(name = "pais_ciudadania", nullable = false)
    private String paisCiudadania;

    @Column(name = "pais_nacimiento", nullable = false)
    private String paisNacimiento;

    @Column(name = "pais_residencia_fiscal", nullable = false)
    private String paisResidenciaFiscal;

    @Column(table = TABLA_DIRECCION, nullable = false)
    private String linea;

    @Column(table = TABLA_DIRECCION, nullable = false)
    private String ciudad;

    @Column(table = TABLA_DIRECCION, nullable = false)
    private String departamento;

    @Column(table = TABLA_DIRECCION, name = "codigo_postal", nullable = false)
    private String codigoPostal;

    @Column(table = TABLA_DIRECCION, name = "pais", nullable = false)
    private String paisDireccion;

    @Column(table = TABLA_DECLARACIONES, name = "persona_control", nullable = false)
    private boolean personaControl;

    @Column(table = TABLA_DECLARACIONES, name = "afiliado_bolsa_finra", nullable = false)
    private boolean afiliadoBolsaFinra;

    @Column(table = TABLA_DECLARACIONES, name = "politicamente_expuesto", nullable = false)
    private boolean politicamenteExpuesto;

    @Column(table = TABLA_DECLARACIONES, name = "familiar_expuesto", nullable = false)
    private boolean familiarExpuesto;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usuario_origen_fondos", joinColumns = @JoinColumn(name = "usuario_id"))
    @Column(name = "origen_codigo")
    @Enumerated(EnumType.STRING)
    private Set<OrigenFondos> origenFondos = EnumSet.noneOf(OrigenFondos.class);

    /** Requerido por JPA. */
    protected DatosBroker() {
    }

    /**
     * El número de {@code identificacion} no se guarda: llegan aparte su versión
     * cifrada y su huella, calculadas por el servicio.
     */
    public DatosBroker(UUID usuarioId, Identificacion identificacion, DocumentoProtegido documento,
            Direccion direccion, Declaraciones declaraciones, Set<OrigenFondos> origenFondos) {
        this.usuarioId = usuarioId;
        this.tipoDocumento = identificacion.tipoDocumento();
        this.numeroDocumentoCifrado = documento.cifrado();
        this.huellaDocumento = documento.huella();
        this.fechaNacimiento = identificacion.fechaNacimiento();
        this.paisCiudadania = identificacion.paisCiudadania();
        this.paisNacimiento = identificacion.paisNacimiento();
        this.paisResidenciaFiscal = identificacion.paisResidenciaFiscal();
        this.linea = direccion.linea().trim();
        this.ciudad = direccion.ciudad().trim();
        this.departamento = direccion.departamento().trim();
        this.codigoPostal = direccion.codigoPostal().trim();
        this.paisDireccion = direccion.pais();
        this.personaControl = declaraciones.personaControl();
        this.afiliadoBolsaFinra = declaraciones.afiliadoBolsaFinra();
        this.politicamenteExpuesto = declaraciones.politicamenteExpuesto();
        this.familiarExpuesto = declaraciones.familiarExpuesto();
        this.origenFondos = EnumSet.copyOf(origenFondos);
    }

    /**
     * Corrección de los datos que rechazó el bróker (HU-08 CA3). {@code documento} es
     * {@code null} si el número no cambia (solo puede cambiar el tipo junto con el número).
     */
    public void corregir(Identificacion identificacion, DocumentoProtegido documento, Direccion direccion) {
        if (documento != null) {
            this.tipoDocumento = identificacion.tipoDocumento();
            this.numeroDocumentoCifrado = documento.cifrado();
            this.huellaDocumento = documento.huella();
        }
        this.fechaNacimiento = identificacion.fechaNacimiento();
        this.paisCiudadania = identificacion.paisCiudadania();
        this.paisNacimiento = identificacion.paisNacimiento();
        this.paisResidenciaFiscal = identificacion.paisResidenciaFiscal();
        this.linea = direccion.linea().trim();
        this.ciudad = direccion.ciudad().trim();
        this.departamento = direccion.departamento().trim();
        this.codigoPostal = direccion.codigoPostal().trim();
        this.paisDireccion = direccion.pais();
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public TipoDocumento getTipoDocumento() {
        return tipoDocumento;
    }

    /** Identificación con el número ya descifrado por quien llama. */
    public Identificacion identificacion(String numeroDocumento) {
        return new Identificacion(tipoDocumento, numeroDocumento, fechaNacimiento, paisCiudadania, paisNacimiento,
            paisResidenciaFiscal);
    }

    public String getNumeroDocumentoCifrado() {
        return numeroDocumentoCifrado;
    }

    public Direccion direccion() {
        return new Direccion(linea, ciudad, departamento, codigoPostal, paisDireccion);
    }

    public Declaraciones declaraciones() {
        return new Declaraciones(personaControl, afiliadoBolsaFinra, politicamenteExpuesto, familiarExpuesto);
    }

    public Set<OrigenFondos> getOrigenFondos() {
        return Collections.unmodifiableSet(origenFondos);
    }

    @Override
    public String toString() {
        // Nunca imprimir el documento, la fecha de nacimiento ni la dirección.
        return "DatosBroker[usuarioId=" + usuarioId + "]";
    }

    /** Identificación de la persona. Países en ISO 3166-1 alfa-3. */
    public record Identificacion(TipoDocumento tipoDocumento, String numeroDocumento, LocalDate fechaNacimiento,
            String paisCiudadania, String paisNacimiento, String paisResidenciaFiscal) {

        @Override
        public String toString() {
            return "Identificacion[tipoDocumento=" + tipoDocumento + "]";
        }
    }

    /** Número de documento cifrado y su huella. */
    public record DocumentoProtegido(String cifrado, String huella) {

        @Override
        public String toString() {
            return "DocumentoProtegido[***]";
        }
    }

    /** Dirección de residencia. */
    public record Direccion(String linea, String ciudad, String departamento, String codigoPostal, String pais) {

        @Override
        public String toString() {
            return "Direccion[pais=" + pais + "]";
        }
    }

    /** Las cuatro declaraciones regulatorias (sí/no). */
    public record Declaraciones(
            boolean personaControl, boolean afiliadoBolsaFinra, boolean politicamenteExpuesto,
            boolean familiarExpuesto) {
    }
}
