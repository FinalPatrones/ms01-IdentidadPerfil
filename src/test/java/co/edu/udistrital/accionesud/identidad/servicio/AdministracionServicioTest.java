package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.identidad.repositorio.CertificacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.PerfilRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.AdministracionServicio.DetalleUsuario;
import co.edu.udistrital.accionesud.identidad.servicio.AdministracionServicio.SolicitudInterno;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** AdministracionServicio y EstadoServicio juntos (el segundo publica E03). */
class AdministracionServicioTest {

    private static final CertificacionComisionista.Datos CERTIFICACION =
        new CertificacionComisionista.Datos("AMV-1", "AMV", LocalDate.of(2030, 1, 1));

    private final JsonMapper json = JsonMapper.builder().build();
    private UsuarioRepositorio usuarios;
    private CertificacionRepositorio certificaciones;
    private PerfilRepositorio perfiles;
    private OutboxRepositorio outbox;
    private SesionServicio sesiones;
    private AdministracionServicio servicio;
    private Usuario administrador;
    private Usuario ana;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        certificaciones = mock(CertificacionRepositorio.class);
        perfiles = mock(PerfilRepositorio.class);
        outbox = mock(OutboxRepositorio.class);
        sesiones = mock(SesionServicio.class);
        PasswordEncoder codificador = mock(PasswordEncoder.class);
        when(codificador.encode(anyString())).thenReturn("hash-aleatorio");
        Clock reloj = Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC);
        EstadoServicio estados = new EstadoServicio(usuarios, outbox, new FabricaEventos(json), sesiones, reloj);
        servicio = new AdministracionServicio(
            usuarios, certificaciones, perfiles, estados, sesiones, codificador, reloj);
        administrador = Usuario.nuevoInterno("admin@ejemplo.com", "Admin", "UD", Fixtures.TELEFONO,
            Set.of(Rol.ADMINISTRADOR), "h", Fixtures.AHORA);
        ana = Fixtures.usuario("hash");
        when(usuarios.findById(administrador.getId())).thenReturn(Optional.of(administrador));
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
        when(usuarios.contarConRol(eq(Rol.ADMINISTRADOR), any())).thenReturn(2L);
    }

    private static SolicitudInterno interno(Set<Rol> roles, CertificacionComisionista.Datos certificacion) {
        return new SolicitudInterno("Carla", "Ruiz", "Carla@Ejemplo.com", Fixtures.TELEFONO, roles, certificacion);
    }

    @Test
    void creaUnInternoActivoConContrasenaAleatoriaYSuCertificacion() {
        DetalleUsuario creado = servicio.crear(interno(EnumSet.of(Rol.COMISIONISTA), CERTIFICACION),
            administrador.getId());

        Usuario carla = creado.usuario();
        assertThat(carla.getCorreo()).isEqualTo("carla@ejemplo.com");
        assertThat(carla.getEstado()).isEqualTo(EstadoUsuario.ACTIVO);
        assertThat(carla.getRoles()).containsExactly(Rol.COMISIONISTA);
        assertThat(carla.getHashContrasena()).isEqualTo("hash-aleatorio");
        verify(usuarios).saveAndFlush(carla);
        ArgumentCaptor<CertificacionComisionista> certificacion = ArgumentCaptor.forClass(
            CertificacionComisionista.class);
        verify(certificaciones).save(certificacion.capture());
        assertThat(certificacion.getValue().datos()).isEqualTo(CERTIFICACION);
        assertThat(certificacion.getValue().getRegistradoEn()).isEqualTo(Fixtures.AHORA);
    }

    @Test
    void crearValidaRolesCertificacionYCorreo() {
        UUID actor = administrador.getId();
        assertThatThrownBy(() -> servicio.crear(interno(EnumSet.noneOf(Rol.class), null), actor))
            .isInstanceOf(DatosRegistroInvalidosException.class);
        assertThatThrownBy(() -> servicio.crear(interno(EnumSet.of(Rol.INVERSIONISTA), null), actor))
            .isInstanceOf(DatosRegistroInvalidosException.class);
        assertThatThrownBy(() -> servicio.crear(interno(EnumSet.of(Rol.COMISIONISTA), null), actor))
            .isInstanceOfSatisfying(DatosRegistroInvalidosException.class,
                e -> assertThat(e.getErrores()).containsKey("certificacion"));
        when(usuarios.existsByCorreo("carla@ejemplo.com")).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(interno(EnumSet.of(Rol.JUNTA_DIRECTIVA), null), actor))
            .isInstanceOf(CorreoYaRegistradoException.class);
    }

    @Test
    void unAltaSimultaneaConElMismoCorreoEsConflicto() {
        when(usuarios.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("ux_usuario_correo"));

        assertThatThrownBy(() -> servicio.crear(interno(EnumSet.of(Rol.JUNTA_DIRECTIVA), null), administrador.getId()))
            .isInstanceOf(CorreoYaRegistradoException.class);
    }

    @Test
    void cambiarRolesReemplazaEInvalidaLosTokens() {
        Usuario carla = Usuario.nuevoInterno("c@ejemplo.com", "C", "R", Fixtures.TELEFONO,
            Set.of(Rol.JUNTA_DIRECTIVA), "h", Fixtures.AHORA);
        when(usuarios.findById(carla.getId())).thenReturn(Optional.of(carla));
        when(certificaciones.existsById(carla.getId())).thenReturn(false);

        servicio.cambiarRoles(carla.getId(), EnumSet.of(Rol.JUNTA_DIRECTIVA, Rol.COMISIONISTA), CERTIFICACION,
            administrador.getId());

        assertThat(carla.getRoles()).containsExactlyInAnyOrder(Rol.JUNTA_DIRECTIVA, Rol.COMISIONISTA);
        verify(sesiones).invalidarAccesos(carla);
        verify(certificaciones).save(any());
    }

    @Test
    void losMismosRolesNoInvalidanNada() {
        servicio.cambiarRoles(ana.getId(), EnumSet.of(Rol.INVERSIONISTA), null, administrador.getId());

        verify(sesiones, never()).invalidarAccesos(any());
    }

    @Test
    void elRolInversionistaSePuedeQuitarYSoloVuelveAQuienTienePerfil() {
        UUID actor = administrador.getId();
        servicio.cambiarRoles(ana.getId(), EnumSet.of(Rol.JUNTA_DIRECTIVA), null, actor);
        assertThat(ana.getRoles()).containsExactly(Rol.JUNTA_DIRECTIVA);
        verify(sesiones).invalidarAccesos(ana);

        when(perfiles.existsById(ana.getId())).thenReturn(true);
        servicio.cambiarRoles(ana.getId(), EnumSet.of(Rol.INVERSIONISTA, Rol.JUNTA_DIRECTIVA), null, actor);
        assertThat(ana.getRoles()).containsExactlyInAnyOrder(Rol.INVERSIONISTA, Rol.JUNTA_DIRECTIVA);

        Usuario carla = Usuario.nuevoInterno("carla@ejemplo.com", "Carla", "UD", Fixtures.TELEFONO,
            Set.of(Rol.OFICIAL_CUMPLIMIENTO), "h", Fixtures.AHORA);
        when(usuarios.findById(carla.getId())).thenReturn(Optional.of(carla));
        assertThatThrownBy(() -> servicio.cambiarRoles(carla.getId(),
            EnumSet.of(Rol.INVERSIONISTA, Rol.OFICIAL_CUMPLIMIENTO), null, actor))
            .isInstanceOfSatisfying(DatosRegistroInvalidosException.class,
                e -> assertThat(e.getErrores().get("roles")).contains("se registró como inversionista"));
    }

    @Test
    void cambiarRolesAplicaLasReglas() {
        UUID actor = administrador.getId();
        assertThatThrownBy(() -> servicio.cambiarRoles(ana.getId(),
            EnumSet.of(Rol.INVERSIONISTA, Rol.COMISIONISTA), null, actor))
            .isInstanceOfSatisfying(DatosRegistroInvalidosException.class,
                e -> assertThat(e.getErrores()).containsKey("certificacion"));
        assertThatThrownBy(() -> servicio.cambiarRoles(administrador.getId(), EnumSet.of(Rol.JUNTA_DIRECTIVA),
            null, actor)).isInstanceOf(ReglaAdministracionException.class)
            .hasMessageContaining("propio");
        assertThatThrownBy(() -> servicio.cambiarRoles(administrador.getId(), EnumSet.noneOf(Rol.class),
            null, UUID.randomUUID())).isInstanceOf(DatosRegistroInvalidosException.class);

        when(usuarios.contarConRol(eq(Rol.ADMINISTRADOR), any())).thenReturn(1L);
        assertThatThrownBy(() -> servicio.cambiarRoles(administrador.getId(), EnumSet.of(Rol.JUNTA_DIRECTIVA),
            null, UUID.randomUUID())).isInstanceOf(ReglaAdministracionException.class)
            .hasMessageContaining("último");
    }

    @Test
    void unaCuentaPendienteNoSeAdministra() {
        Usuario pendiente = Fixtures.usuarioPendiente("h");
        when(usuarios.findById(pendiente.getId())).thenReturn(Optional.of(pendiente));

        assertThatThrownBy(() -> servicio.cambiarEstado(pendiente.getId(), EstadoUsuario.INACTIVO, "motivo",
            administrador.getId())).isInstanceOf(ReglaAdministracionException.class);
        assertThatThrownBy(() -> servicio.detalle(UUID.randomUUID())).isInstanceOf(UsuarioNoEncontradoException.class);
    }

    @Test
    void restringirPublicaE03ConElActorEInvalidaLosAccesos() {
        DetalleUsuario detalle = servicio.cambiarEstado(ana.getId(), EstadoUsuario.OPERACIONES_RESTRINGIDAS,
            " Revisión ", administrador.getId());

        assertThat(detalle.usuario().getEstado()).isEqualTo(EstadoUsuario.OPERACIONES_RESTRINGIDAS);
        ArgumentCaptor<EventoOutbox> evento = ArgumentCaptor.forClass(EventoOutbox.class);
        verify(outbox).save(evento.capture());
        JsonNode cuerpo = json.readTree(evento.getValue().getPayload());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo("UsuarioEstadoCambiado");
        assertThat(cuerpo.path("estadoAnterior").stringValue()).isEqualTo("ACTIVO");
        assertThat(cuerpo.path("estadoNuevo").stringValue()).isEqualTo("OPERACIONES_RESTRINGIDAS");
        assertThat(cuerpo.path("motivo").stringValue()).isEqualTo("Revisión");
        assertThat(cuerpo.path("actorId").stringValue()).isEqualTo(administrador.getId().toString());
        verify(sesiones).invalidarAccesos(ana);
        verify(sesiones, never()).revocarTodas(any());
    }

    @Test
    void desactivarCierraTodasLasSesionesYElMismoEstadoNoPublica() {
        servicio.cambiarEstado(ana.getId(), EstadoUsuario.INACTIVO, "Cierre", administrador.getId());
        verify(sesiones).revocarTodas(ana);

        servicio.cambiarEstado(ana.getId(), EstadoUsuario.INACTIVO, "Otra vez", administrador.getId());
        verify(outbox).save(any());
    }

    @Test
    void cambiarEstadoAplicaLasReglas() {
        UUID actor = administrador.getId();
        assertThatThrownBy(() -> servicio.cambiarEstado(ana.getId(), EstadoUsuario.PENDIENTE_VERIFICACION, "m",
            actor)).isInstanceOf(DatosRegistroInvalidosException.class);
        assertThatThrownBy(() -> servicio.cambiarEstado(actor, EstadoUsuario.INACTIVO, "m", actor))
            .isInstanceOf(ReglaAdministracionException.class);
        when(usuarios.contarConRol(eq(Rol.ADMINISTRADOR), any())).thenReturn(1L);
        assertThatThrownBy(() -> servicio.cambiarEstado(actor, EstadoUsuario.INACTIVO, "m", UUID.randomUUID()))
            .isInstanceOf(ReglaAdministracionException.class);
        verify(outbox, never()).save(any());
    }

    @Test
    void listarDelegaConElFiltroYLaPagina() {
        when(usuarios.findAll(org.mockito.ArgumentMatchers.<Specification<Usuario>>any(), any(Pageable.class)))
            .thenReturn(new PageImpl<>(java.util.List.of(ana)));

        assertThat(servicio.listar(Rol.INVERSIONISTA, EstadoUsuario.ACTIVO, "ana_%", 0, 20)).containsExactly(ana);
        assertThat(AdministracionServicio.filtro(null, null, null)).isNotNull();
        verify(usuarios, never()).existsByCorreo(isNull());
    }

    @Test
    void elDetalleIncluyeLaCertificacion() {
        CertificacionComisionista registrada = new CertificacionComisionista(ana.getId());
        registrada.registrar(CERTIFICACION, administrador.getId(), Fixtures.AHORA);
        when(certificaciones.findById(ana.getId())).thenReturn(Optional.of(registrada));

        assertThat(servicio.detalle(ana.getId()).certificacion()).isEqualTo(CERTIFICACION);
    }
}
