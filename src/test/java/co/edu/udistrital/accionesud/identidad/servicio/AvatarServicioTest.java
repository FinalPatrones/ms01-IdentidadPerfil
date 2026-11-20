package co.edu.udistrital.accionesud.identidad.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.identidad.Fixtures;
import co.edu.udistrital.accionesud.identidad.PropiedadesAvatares;
import co.edu.udistrital.accionesud.identidad.avatar.AlmacenAvatares;
import co.edu.udistrital.accionesud.identidad.avatar.AlmacenNoDisponibleException;
import co.edu.udistrital.accionesud.identidad.avatar.AsociacionesMs12;
import co.edu.udistrital.accionesud.identidad.avatar.PaletaAvatar;
import co.edu.udistrital.accionesud.identidad.avatar.ProcesadorFoto;
import co.edu.udistrital.accionesud.identidad.dominio.AvatarUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.TipoAvatar;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.dominio.UsuarioCreado;
import co.edu.udistrital.accionesud.identidad.repositorio.AvatarRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio.Imagen;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio.VistaAvatar;
import co.edu.udistrital.accionesud.identidad.sesion.ContadoresRedis;
import co.edu.udistrital.accionesud.identidad.sesion.DemasiadosIntentosException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AvatarServicioTest {

    /** db21 en memoria. */
    static class AlmacenEnMemoria implements AlmacenAvatares {
        final Map<String, byte[]> blobs = new HashMap<>();
        final List<String> borrados = new ArrayList<>();
        boolean configurado = true;
        boolean caido;

        @Override
        public boolean disponible() {
            return configurado;
        }

        @Override
        public void subir(String nombre, byte[] contenido, String tipoContenido) {
            if (caido) {
                throw new AlmacenNoDisponibleException("caído");
            }
            blobs.putIfAbsent(nombre, contenido);
        }

        @Override
        public byte[] leer(String nombre) {
            return blobs.get(nombre);
        }

        @Override
        public void borrar(String nombre) {
            borrados.add(nombre);
            blobs.remove(nombre);
        }
    }

    private final Map<UUID, AvatarUsuario> filas = new HashMap<>();
    private final AvatarRepositorio avatares = mock(AvatarRepositorio.class);
    private final UsuarioRepositorio usuarios = mock(UsuarioRepositorio.class);
    private final ProcesadorFoto procesador = mock(ProcesadorFoto.class);
    private final AsociacionesMs12 asociaciones = mock(AsociacionesMs12.class);
    private final ContadoresRedis contadores = mock(ContadoresRedis.class);
    private final AlmacenEnMemoria almacen = new AlmacenEnMemoria();
    private AvatarServicio servicio;

    private Usuario ana;
    private Usuario beto;
    private Usuario comisionista;

    @BeforeEach
    void preparar() {
        when(avatares.findById(any())).thenAnswer(i -> Optional.ofNullable(filas.get(i.<UUID>getArgument(0))));
        when(avatares.save(any())).thenAnswer(i -> {
            AvatarUsuario fila = i.getArgument(0);
            filas.put(fila.getUsuarioId(), fila);
            return fila;
        });
        when(avatares.findBySubidoABlobFalse(any()))
            .thenAnswer(i -> filas.values().stream().filter(f -> !f.isSubidoABlob()).toList());
        when(procesador.procesar(any())).thenAnswer(i -> i.getArgument(0));
        when(contadores.incrementar(anyString(), any())).thenReturn(1L);

        ana = Fixtures.usuario("hash");
        beto = Usuario.nuevoInversionista("beto@x.co", "Beto", "Ruiz", Fixtures.TELEFONO, "hash", Fixtures.AHORA);
        comisionista = Usuario.nuevoInterno("com@x.co", "Carla", "Mesa", Fixtures.TELEFONO,
            Set.of(Rol.COMISIONISTA), "hash", Fixtures.AHORA);
        for (Usuario u : List.of(ana, beto, comisionista)) {
            when(usuarios.findById(u.getId())).thenReturn(Optional.of(u));
        }

        PropiedadesAvatares propiedades = new PropiedadesAvatares("c", "avatares", "sig=1", "",
            Duration.ofSeconds(1), 10, 50, "http://ms12", Duration.ofMillis(500), Duration.ofSeconds(60));
        servicio = new AvatarServicio(avatares, usuarios, almacen, procesador, asociaciones, contadores,
            propiedades, Clock.fixed(Fixtures.AHORA, ZoneOffset.UTC), Runnable::run);
    }

    @Test
    void alCrearUsuarioGuardaSuColorYSubeElSvgTrasElCommit() {
        UsuarioCreado evento = new UsuarioCreado(ana.getId());
        servicio.alCrearUsuario(evento);
        AvatarUsuario fila = filas.get(ana.getId());
        assertThat(fila.getColor()).isEqualTo(PaletaAvatar.color(ana.getId()));
        assertThat(fila.isSubidoABlob()).isFalse();

        servicio.subirTrasCrear(evento);

        String blob = "usuarios/" + ana.getId() + "/predeterminado-v1.svg";
        assertThat(new String(almacen.blobs.get(blob), StandardCharsets.UTF_8)).contains(fila.getColor());
        assertThat(fila.isSubidoABlob()).isTrue();
    }

    @Test
    void siDb21FallaElRegistroSigueYElReconciliadorLoSubeDespues() {
        almacen.caido = true;
        servicio.alCrearUsuario(new UsuarioCreado(ana.getId()));
        servicio.subirTrasCrear(new UsuarioCreado(ana.getId()));
        assertThat(filas.get(ana.getId()).isSubidoABlob()).isFalse();

        servicio.reconciliar();
        assertThat(filas.get(ana.getId()).isSubidoABlob()).isFalse();

        almacen.caido = false;
        servicio.reconciliar();
        assertThat(filas.get(ana.getId()).isSubidoABlob()).isTrue();
    }

    @Test
    void sinCredencialesNoSubeNadaNiReconcilia() {
        almacen.configurado = false;
        servicio.subirPredeterminado(ana.getId());
        servicio.reconciliar();
        assertThat(almacen.blobs).isEmpty();
        assertThatThrownBy(() -> servicio.subirFoto(ana.getId(), new byte[] {1}))
            .isInstanceOf(AlmacenNoDisponibleException.class);
    }

    @Test
    void laVistaInternaSoloExisteParaUsuariosQueExisten() {
        when(usuarios.existsById(ana.getId())).thenReturn(true);
        assertThat(servicio.vistaInterna(ana.getId())).get().extracting(VistaAvatar::tipo)
            .isEqualTo(TipoAvatar.PREDETERMINADO);
        assertThat(servicio.vistaInterna(UUID.randomUUID())).isEmpty();
    }

    @Test
    void laVistaTraeColorYUrlVersionada() {
        VistaAvatar vista = servicio.vista(ana.getId());
        assertThat(vista.tipo()).isEqualTo(TipoAvatar.PREDETERMINADO);
        assertThat(vista.color()).isEqualTo(PaletaAvatar.color(ana.getId()));
        assertThat(vista.url()).isEqualTo("/api/usuarios/" + ana.getId() + "/avatar?v=p1");
    }

    @Test
    void subirFotoGuardaVersionNuevaYBorraLaAnterior() {
        VistaAvatar primera = servicio.subirFoto(ana.getId(), new byte[] {1});
        VistaAvatar segunda = servicio.subirFoto(ana.getId(), new byte[] {2});

        assertThat(primera.url()).endsWith("?v=f1");
        assertThat(segunda.tipo()).isEqualTo(TipoAvatar.FOTO);
        assertThat(segunda.url()).endsWith("?v=f2");
        String v2 = "usuarios/" + ana.getId() + "/foto-v2.png";
        assertThat(almacen.blobs).containsKey(v2);
        assertThat(almacen.borrados).containsExactly("usuarios/" + ana.getId() + "/foto-v1.png");
        assertThat(filas.get(ana.getId()).getSha256()).isEqualTo(PaletaAvatar.hex(new byte[] {2}));
    }

    @Test
    void quitarFotoVuelveAlIconoYBorraLaFoto() {
        servicio.subirFoto(ana.getId(), new byte[] {1});
        VistaAvatar vista = servicio.quitarFoto(ana.getId());
        assertThat(vista.tipo()).isEqualTo(TipoAvatar.PREDETERMINADO);
        assertThat(vista.url()).endsWith("?v=p1");
        assertThat(almacen.borrados).containsExactly("usuarios/" + ana.getId() + "/foto-v1.png");

        servicio.quitarFoto(ana.getId());
        assertThat(almacen.borrados).hasSize(1);
    }

    @Test
    void limitaLosCambiosDeFotoPorHora() {
        when(contadores.incrementar(anyString(), any())).thenReturn(11L);
        when(contadores.restante(anyString())).thenReturn(Duration.ofMinutes(30));
        assertThatThrownBy(() -> servicio.subirFoto(ana.getId(), new byte[] {1}))
            .isInstanceOf(DemasiadosIntentosException.class);
        verify(procesador, never()).procesar(any());
    }

    @Test
    void laImagenPredeterminadaEsElSvgYLaFotoSeLeeDeDb21() {
        Imagen svg = servicio.imagen(ana.getId(), EnumSet.of(Rol.INVERSIONISTA), ana.getId());
        assertThat(svg.tipoContenido()).isEqualTo(AvatarServicio.SVG);
        assertThat(new String(svg.contenido(), StandardCharsets.UTF_8)).startsWith("<svg");

        servicio.subirFoto(ana.getId(), new byte[] {7});
        Imagen foto = servicio.imagen(ana.getId(), EnumSet.of(Rol.INVERSIONISTA), ana.getId());
        assertThat(foto.tipoContenido()).isEqualTo(AvatarServicio.PNG);
        assertThat(foto.contenido()).containsExactly(7);
        assertThat(foto.etag()).isEqualTo(PaletaAvatar.hex(new byte[] {7}));
    }

    @Test
    void quienVeLaImagenDeQuien() {
        Set<Rol> inversionista = EnumSet.of(Rol.INVERSIONISTA);
        Set<Rol> rolComisionista = EnumSet.of(Rol.COMISIONISTA);

        // Otro inversionista: no.
        assertThatThrownBy(() -> servicio.imagen(beto.getId(), inversionista, ana.getId()))
            .isInstanceOf(UsuarioNoEncontradoException.class);
        // El administrador: sí.
        assertThat(servicio.imagen(beto.getId(), EnumSet.of(Rol.ADMINISTRADOR), ana.getId())).isNotNull();
        // Cualquiera ve la del comisionista.
        assertThat(servicio.imagen(ana.getId(), inversionista, comisionista.getId())).isNotNull();
        // El comisionista ve la de su cliente solo con asociación vigente.
        when(asociaciones.vigente(comisionista.getId(), ana.getId())).thenReturn(true);
        assertThat(servicio.imagen(comisionista.getId(), rolComisionista, ana.getId())).isNotNull();
        assertThatThrownBy(() -> servicio.imagen(comisionista.getId(), rolComisionista, beto.getId()))
            .isInstanceOf(UsuarioNoEncontradoException.class);
        // Usuario inexistente.
        assertThatThrownBy(() -> servicio.imagen(ana.getId(), inversionista, UUID.randomUUID()))
            .isInstanceOf(UsuarioNoEncontradoException.class);
    }

    @Test
    void siBorrarLaFotoAnteriorFallaNoSeRompeLaSubida() {
        AlmacenEnMemoria quisquilloso = new AlmacenEnMemoria() {
            @Override
            public void borrar(String nombre) {
                throw new AlmacenNoDisponibleException("no");
            }
        };
        AvatarServicio otro = new AvatarServicio(avatares, usuarios, quisquilloso, procesador, asociaciones,
            contadores, new PropiedadesAvatares("c", "a", "s", "", Duration.ofSeconds(1), 10, 50, "",
                Duration.ofMillis(1), Duration.ofSeconds(1)), Clock.systemUTC(), Runnable::run);
        otro.subirFoto(ana.getId(), new byte[] {1});
        assertThat(otro.subirFoto(ana.getId(), new byte[] {2}).url()).endsWith("?v=f2");
    }

    @Test
    void laImagenSeComparaPorContenido() {
        Imagen una = new Imagen(new byte[] {1, 2}, AvatarServicio.PNG, "e");
        Imagen otra = new Imagen(new byte[] {1, 2}, AvatarServicio.PNG, "e");
        assertThat(una).isEqualTo(otra).hasSameHashCodeAs(otra)
            .isNotEqualTo(new Imagen(new byte[] {3}, AvatarServicio.PNG, "e"));
        assertThat(una.toString()).contains("2 bytes").contains("etag=e");
    }
}
