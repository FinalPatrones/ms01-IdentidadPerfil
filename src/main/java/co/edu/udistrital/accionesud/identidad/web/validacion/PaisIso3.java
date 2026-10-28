package co.edu.udistrital.accionesud.identidad.web.validacion;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Código de país ISO 3166-1 alfa-3 en mayúsculas ({@code COL}, {@code USA}); {@code null} es válido. */
@Documented
@Constraint(validatedBy = PaisIso3Validador.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface PaisIso3 {

    String message() default "debe ser un código de país ISO 3166-1 alfa-3 (COL, USA…)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
