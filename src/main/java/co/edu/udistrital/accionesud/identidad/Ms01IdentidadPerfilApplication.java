package co.edu.udistrital.accionesud.identidad;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class Ms01IdentidadPerfilApplication {

    public static void main(String[] args) {
        SpringApplication.run(Ms01IdentidadPerfilApplication.class, args);
    }

}
