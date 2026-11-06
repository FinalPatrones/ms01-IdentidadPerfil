package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.AceptacionAcuerdo;
import co.edu.udistrital.accionesud.identidad.dominio.DatosBroker;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.NivelExperiencia;
import co.edu.udistrital.accionesud.identidad.dominio.OrigenFondos;
import co.edu.udistrital.accionesud.identidad.dominio.Perfil;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.TipoDocumento;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.AceptacionAcuerdoRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.DatosBrokerRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class RegistroServicioTest {

    private UsuarioRepositorio usuarios;
    private DatosBrokerRepositorio datosBroker;
    private PerfilRepositorio perfiles;
    private AceptacionAcuerdoRepositorio aceptaciones;
    private BCryptPasswordEncoder codificador;
    private RegistroServicio servicio;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        datosBroker = mock(DatosBrokerRepositorio.class);
        perfiles = mock(PerfilRepositorio.class);
        aceptaciones = mock(AceptacionAcuerdoRepositorio.class);
        codificador = new BCryptPasswordEncoder(4);
        servicio = new RegistroServicio(usuarios, datosBroker, perfiles, aceptaciones, codificador,
            DatosBrokerServicioTest.CIFRADO, Fixtures.propiedadesRegistro(),
            Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC));
    }

    @Test
    void creaUnInversionistaPendienteDeVerificarConLaContrasenaHasheada() {
        Usuario usuario = servicio.registrar(Fixtures.solicitud(), Fixtures.IP);

        assertThat(usuario.getCorreo()).isEqualTo("ana@ejemplo.com");
        assertThat(usuario.getRoles()).containsExactly(Rol.INVERSIONISTA);
        assertThat(usuario.getEstado()).isEqualTo(EstadoUsuario.PENDIENTE_VERIFICACION);
        assertThat(usuario.getCreadoEn()).isEqualTo(Fixtures.AHORA);
        assertThat(codificador.matches("Secreta123", usuario.getHashContrasena())).isTrue();
        verify(usuarios).saveAndFlush(usuario);
    }

    @Test
    void guardaLosDatosDelBrokerElPerfilYLaFirmaDelAcuerdo() {
        Usuario usuario = servicio.registrar(Fixtures.solicitud(), Fixtures.IP);

        ArgumentCaptor<DatosBroker> datos = ArgumentCaptor.forClass(DatosBroker.class);
        verify(datosBroker).saveAndFlush(datos.capture());
        assertThat(datos.getValue().getUsuarioId()).isEqualTo(usuario.getId());
        // El número se guarda cifrado (con IV aleatorio) y se recupera igual al descifrarlo.
        String cifrado = datos.getValue().getNumeroDocumentoCifrado();
        assertThat(cifrado).doesNotContain(Fixtures.DOCUMENTO);
        assertThat(DatosBrokerServicioTest.CIFRADO.descifrar(cifrado)).isEqualTo(Fixtures.DOCUMENTO);
        assertThat(datos.getValue().identificacion("x").tipoDocumento()).isEqualTo(TipoDocumento.CC);
        assertThat(datos.getValue().direccion()).isEqualTo(Fixtures.direccion());
        assertThat(datos.getValue().getOrigenFondos()).containsExactlyInAnyOrder(
            OrigenFondos.EMPLEO, OrigenFondos.AHORROS);
        assertThat(datos.getValue().declaraciones().politicamenteExpuesto()).isFalse();
        assertThat(datos.getValue().toString()).doesNotContain(Fixtures.DOCUMENTO).doesNotContain("Calle");

        ArgumentCaptor<Perfil> perfil = ArgumentCaptor.forClass(Perfil.class);
        verify(perfiles).save(perfil.capture());
        assertThat(perfil.getValue().getNivel()).isEqualTo(NivelExperiencia.PRINCIPIANTE);
        assertThat(perfil.getValue().getInteresesMercado()).containsExactly("NASDAQ");
        assertThat(perfil.getValue().getInteresesSector()).containsExactly("TECNOLOGIA");
        assertThat(perfil.getValue().getPremiumHasta()).isNull();
        assertThat(perfil.getValue().getCuentaBrokerEstado()).isNull();

        ArgumentCaptor<AceptacionAcuerdo> firmas = ArgumentCaptor.forClass(AceptacionAcuerdo.class);
        verify(aceptaciones, times(2)).save(firmas.capture());
        assertThat(firmas.getAllValues()).extracting(AceptacionAcuerdo::getAcuerdo)
            .containsExactlyInAnyOrder(AceptacionAcuerdo.CLIENTE_ALPACA, AceptacionAcuerdo.HABEAS_DATOS);
        assertThat(firmas.getAllValues()).allSatisfy(firma -> {
            assertThat(firma.getUsuarioId()).isEqualTo(usuario.getId());
            assertThat(firma.getFirmadoEn()).isEqualTo(Fixtures.AHORA);
            assertThat(firma.getIp()).isEqualTo(Fixtures.IP);
        });
        assertThat(firmas.getAllValues().stream()
            .filter(firma -> AceptacionAcuerdo.CLIENTE_ALPACA.equals(firma.getAcuerdo()))
            .findFirst().orElseThrow().getVersion()).isEqualTo("acuerdo-v1");
        assertThat(firmas.getAllValues().stream()
            .filter(firma -> AceptacionAcuerdo.HABEAS_DATOS.equals(firma.getAcuerdo()))
            .findFirst().orElseThrow().getVersion()).isEqualTo("habeas-v1");
    }

    @Test
    void rechazaAMenoresDeEdad() {
        LocalDate diecisieteAnios = LocalDate.of(2008, 10, 26);

        assertThatThrownBy(() -> servicio.registrar(Fixtures.solicitud(diecisieteAnios), Fixtures.IP))
            .isInstanceOfSatisfying(DatosRegistroInvalidosException.class,
                e -> assertThat(e.getErrores()).containsKey("identificacion.fechaNacimiento"));
        verify(usuarios, never()).saveAndFlush(any());
    }

    @Test
    void aceptaAQuienCumple18Hoy() {
        assertThat(servicio.registrar(Fixtures.solicitud(LocalDate.of(2008, 10, 25)), Fixtures.IP)).isNotNull();
    }

    @Test
    void rechazaUnCorreoYaRegistradoSinImportarMayusculas() {
        when(usuarios.existsByCorreo("ana@ejemplo.com")).thenReturn(true);

        assertThatThrownBy(() -> servicio.registrar(Fixtures.solicitud(), Fixtures.IP))
            .isInstanceOf(CorreoYaRegistradoException.class);
        verify(usuarios, never()).saveAndFlush(any());
    }

    @Test
    void rechazaUnDocumentoYaRegistrado() {
        // La huella no distingue espacios ni mayúsculas: " 1012345678 " es el mismo documento.
        String huella = DatosBrokerServicioTest.CIFRADO.huella(TipoDocumento.CC, Fixtures.DOCUMENTO);
        when(datosBroker.existsByTipoDocumentoAndHuellaDocumento(TipoDocumento.CC, huella)).thenReturn(true);

        assertThatThrownBy(() -> servicio.registrar(Fixtures.solicitud(), Fixtures.IP))
            .isInstanceOf(DocumentoYaRegistradoException.class);
        verify(usuarios, never()).saveAndFlush(any());
    }

    @Test
    void unRegistroSimultaneoConElMismoCorreoEsCorreoRepetido() {
        when(usuarios.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("ux_usuario_correo"));

        assertThatThrownBy(() -> servicio.registrar(Fixtures.solicitud(), Fixtures.IP))
            .isInstanceOf(CorreoYaRegistradoException.class);
        verify(perfiles, never()).save(any());
    }

    @Test
    void unRegistroSimultaneoConElMismoDocumentoEsDocumentoRepetido() {
        when(datosBroker.saveAndFlush(any()))
            .thenThrow(new DataIntegrityViolationException("violates \"ux_identificacion_documento\""));

        assertThatThrownBy(() -> servicio.registrar(Fixtures.solicitud(), Fixtures.IP))
            .isInstanceOf(DocumentoYaRegistradoException.class);
    }

    @Test
    void laSolicitudNoImprimeDatosSensibles() {
        assertThat(Fixtures.solicitud().toString())
            .doesNotContain("Secreta123").doesNotContain(Fixtures.DOCUMENTO).doesNotContain("Calle");
        assertThat(Fixtures.identificacion(LocalDate.of(1998, 4, 12)).toString()).doesNotContain(Fixtures.DOCUMENTO);
        assertThat(Fixtures.direccion().toString()).doesNotContain("Calle");
    }
}
