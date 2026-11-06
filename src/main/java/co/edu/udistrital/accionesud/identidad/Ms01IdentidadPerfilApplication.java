package co.edu.udistrital.accionesud.identidad;

import co.edu.udistrital.accionesud.identidad.eventos.PropiedadesOutbox;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({
    PropiedadesMs01.class,
    PropiedadesSesion.class,
    PropiedadesRegistro.class,
    PropiedadesAdministracion.class,
    PropiedadesOutbox.class
})
public class Ms01IdentidadPerfilApplication {

    public static void main(String[] args) {
        SpringApplication.run(Ms01IdentidadPerfilApplication.class, args);
    }

}
